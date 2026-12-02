package app.cleanframe.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

/** What Home says under the clock: date, weather, music, calendar and headlines. Polled off the main thread. */
object Info {
    /** The TV's own name from its settings ("Living Room TV"), or its model. */
    fun deviceName(c: android.content.Context): String =
        runCatching { android.provider.Settings.Global.getString(c.contentResolver, "device_name") }.getOrNull()?.takeIf { it.isNotBlank() } ?: android.os.Build.MODEL

    var playing by mutableStateOf(JSONObject())
    var weather by mutableStateOf<JSONObject?>(null)  // {temp, code, day, at}
    var ha by mutableStateOf(JSONObject())
    var news by mutableStateOf("")
    var calendar by mutableStateOf("")
    var events by mutableStateOf(listOf<JSONObject>())  // up to three within three days, for the Widgets card
    /** Continue watching: rows apps publish to Android's Watch Next list (WatchNext.java). */
    data class Watch(val id: String, val pkg: String, val title: String, val sub: String, val progress: Float, val card: Boolean)
    var watch by mutableStateOf(listOf<Watch>())
    var watchAllowed by mutableStateOf(false)
    /** Top Shelf (Shelf layout): an app's recommendations from TopShelf.java, by package. */
    data class Rec(val title: String, val sub: String, val card: String, val hero: String, val url: String, val progress: Float = 0f, val watch: String = "")
    data class Shelf(val service: String, val items: List<Rec>)
    var shelf by mutableStateOf(mapOf<String, Shelf>())
    fun shelfIndex(json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        val img = Regex("^/topshelf/img/[0-9a-f]+-(card|hero)\\.jpg$")
        shelf = o.keys().asSequence().mapNotNull { pkg ->
            val e = o.optJSONObject(pkg) ?: return@mapNotNull null; val a = e.optJSONArray("items") ?: return@mapNotNull null
            val items = (0 until a.length()).mapNotNull { n -> a.optJSONObject(n)?.takeIf { it.has("title") && img.matches(it.optString("card")) && img.matches(it.optString("hero")) }
                ?.let { Rec(it.optString("title"), it.optString("sub"), it.optString("card"), it.optString("hero"), it.optString("url")) } }
            if (items.isEmpty()) null else pkg to Shelf(e.optString("service"), items)
        }.toMap()
    }
    private var watchAt = 0L
    private val worker = Executors.newSingleThreadExecutor()
    private var weatherAt = 0L
    private var weatherPlace = "\u0000"
    private var slowAt = 0L

    fun playing(s: Shore) = playing.optBoolean("playing")
    /** Paused anywhere: the Music button stays for ten minutes so it can be resumed (musicPaused in main.js). */
    var pausedUntil by mutableStateOf(0L)
    fun musicAvailable(s: Shore) = playing(s) || playing.optBoolean("access") && pausedUntil > maxOf(s.minute, System.currentTimeMillis())
    fun haConnected(s: Shore) = ha.optString("status") == "ok" || (ha.optJSONObject("states")?.length() ?: 0) > 0

    /** Night: always, or between the chosen hours (nhours "22-6"). */
    fun night(s: Shore): Boolean {
        s.minute
        return when (s.v("night")) {
            "always" -> true
            "scheduled" -> {
                val (a, b) = s.v("nhours").split("-").map { it.toIntOrNull() ?: 0 }
                val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                if (a > b) h >= a || h < b else h in a until b
            }
            else -> false
        }
    }

    /**
     * The lines after the first, as clockExtras() in main.js, each with its icon: what's playing (the level meter, and
     * the app after a dash), the sleep timer, today's ad blocking, and the next calendar event.
     */
    fun extras(s: Shore): List<Pair<String, String>> {
        s.minute; s.tick
        val out = mutableListOf<Pair<String, String>>()
        if (s.on("cplaying") && playing(s)) {
            val t = playing.optString("title"); val a = playing.optString("artist"); val app = playing.optString("app")
            out += (if (s.on("cwave")) "wave" else "") to (t + (if (a.isNotEmpty()) " · $a" else "") + (if (app.isNotEmpty()) " — $app" else ""))
        }
        val sleep = Sleep.at(s.ctx)
        if (sleep > System.currentTimeMillis()) {
            val m = ((sleep - System.currentTimeMillis() + 59_999) / 60_000).toInt().coerceAtLeast(1)
            out += "w-moon" to T(if (m >= 60) "Sleep in ${m / 60} hr ${m % 60} min" else "Sleep in $m min")
        }
        adLine(s).takeIf { it.isNotEmpty() }?.let { out += "shield" to T(it) }
        if (s.on("ccal") && calendar.isNotEmpty() && widgetEvents(s).isEmpty()) out += "calendar" to calendar
        countdown(s)?.let { out += "gift" to it }
        return out
    }

    /**
     * The nearest countdown set on the phone: "12 days to Christmas", "Tomorrow: Mum’s birthday" or "Today: …".
     * Yearly ones come back each year; a one-off one disappears after its day.
     */
    fun countdown(s: Shore): String? {
        val list = runCatching { org.json.JSONArray(s.phone?.countdowns() ?: "[]") }.getOrNull() ?: return null
        val today = java.time.LocalDate.now()
        val next = (0 until list.length()).mapNotNull { n ->
            val o = list.optJSONObject(n) ?: return@mapNotNull null
            var d = runCatching { java.time.LocalDate.parse(o.optString("date")) }.getOrNull() ?: return@mapNotNull null
            if (o.optBoolean("yearly")) { d = runCatching { d.withYear(today.year) }.getOrDefault(d); if (d.isBefore(today)) d = d.plusYears(1) }
            if (d.isBefore(today)) null else java.time.temporal.ChronoUnit.DAYS.between(today, d).toInt() to o.optString("name")
        }.minByOrNull { it.first } ?: return null
        val (days, name) = next
        return when (days) { 0 -> T("Today: $name"); 1 -> T("Tomorrow: $name"); else -> T("$days days to $name") }
    }

    /** "12.4% blocked today" or "Blocking paused · 4 min" (adLine() in addons/adblock-ui.js); "" until the server answers. */
    fun adLine(s: Shore): String {
        if (!s.on("aad")) return ""
        val m = runCatching { JSONObject(AdBlock.get(s.ctx).info()) }.getOrNull() ?: return ""
        if (!m.optBoolean("configured") || m.optString("status") != "ok") return ""
        if (!m.optBoolean("blocking", true)) {
            val until = m.optLong("until")
            val left = if (until > 0) ((until - System.currentTimeMillis() + 59_999) / 60_000).coerceAtLeast(1) else 0
            return if (left > 0) "Blocking paused · $left min" else "Blocking off"
        }
        val total = m.optLong("total", -1); val blocked = m.optLong("blocked", -1)
        if (total <= 0 || blocked < 0) return ""
        val pct = Math.round(blocked * 1000.0 / total) / 10.0
        return (if (pct == Math.floor(pct)) pct.toLong().toString() else pct.toString()) + "% blocked today"
    }

    /** The first caption line in parts, as .cap-date in main.js: the date, then the weather icon (Weather icon on), then the weather and inside. */
    data class CapDate(val before: String, val icon: String, val after: String)

    fun capDate(s: Shore): CapDate? {
        val date = if (s.on("cdate")) dateText() else ""
        val w = if (s.on("cweather")) weatherText(s).orEmpty() else ""
        val inside = if (widgetHome(s).isNotEmpty()) "" else Ha.inside(s) // the Home card shows it
        if (date.isEmpty() && w.isEmpty() && inside.isEmpty()) return null
        val icon = if (w.isNotEmpty() && s.on("wicon")) weatherIcon() else ""
        return CapDate(date + if (date.isNotEmpty() && w.isNotEmpty()) "  ·  " else "", icon,
            w + (if ((date.isNotEmpty() || w.isNotEmpty()) && inside.isNotEmpty()) "  ·  " else "") + inside)
    }

    /** Weekday, day and month in the TV's language, no year (dateText() in main.js: "понеділок, 26 жовтня"). */
    fun dateText(): String = java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), Locale.getDefault()).format(Date())

    // ---- Widgets add-on (addons/widgets.js): forecast, upcoming events, Smart home
    fun widgetsOn(s: Shore) = s.on("cwidget") && !s.shelf

    /** Today and the next two days in the chosen unit: (day name, icon, high, low). */
    fun widgetDays(s: Shore): List<List<String>> {
        if (!widgetsOn(s) || !s.on("cweather")) return emptyList()
        val w = weather ?: return emptyList(); if (System.currentTimeMillis() - w.optLong("at") > 3 * 3600_000L) return emptyList()
        val a = w.optJSONArray("days") ?: return emptyList(); val f = s.v("wunit") == "f"
        fun u(c: Double) = Math.round(if (f) c * 9 / 5 + 32 else c).toString()
        return (0 until a.length()).mapNotNull { n -> a.optJSONObject(n)?.let { d ->
            val day = if (n == 0) T("Today") else runCatching { java.text.SimpleDateFormat("EEE", Locale.getDefault()).format(java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(d.optString("date"))!!) }.getOrDefault("")
            listOf(day, iconFor(d.optInt("code"), true), u(d.optDouble("hi")), u(d.optDouble("lo")))
        } }
    }

    fun widgetEvents(s: Shore): List<JSONObject> = if (!widgetsOn(s) || !s.on("ccal")) emptyList() else events

    /** Inside reading, lights on and open doors or windows, at most three rows: (icon, text). */
    fun widgetHome(s: Shore): List<Pair<String, String>> {
        if (!widgetsOn(s) || !Ha.shown(s)) return emptyList()
        val m = Ha.model(); val out = mutableListOf<Pair<String, String>>()
        Ha.inside(s).takeIf { it.isNotEmpty() }?.let { out += "w-thermo" to it }
        val lit = m.rooms.sumOf { it.on }
        if (lit > 0) out += "w-bulb" to T(if (lit == 1) "1 light on" else "$lit lights on")
        m.open.take(2).forEach { out += "w-door" to it }
        return out.take(3)
    }

    /** weather.js iconName(): clear and partly cloudy have night versions; "" when old or unknown. */
    fun weatherIcon(): String {
        val w = weather ?: return ""
        if (System.currentTimeMillis() - w.optLong("at") > 3 * 3600_000L) return ""
        return iconFor(w.optInt("code"), w.optInt("day", 1) != 0)
    }

    fun iconFor(code: Int, day: Boolean): String {
        return when {
            code == 0 -> if (day) "sun" else "moon"
            code <= 2 -> if (day) "partly" else "partly-night"
            code == 3 -> "cloud"; code == 45 || code == 48 -> "fog"; code in 51..57 -> "drizzle"
            code in 61..67 || code in 80..82 -> "rain"; code in 71..77 || code == 85 || code == 86 -> "snow"; code >= 95 -> "storm"
            else -> ""
        }
    }

    fun weatherText(s: Shore): String? {
        val w = weather ?: return null
        if (System.currentTimeMillis() - w.optLong("at") > 3 * 3600_000L) return null
        val c = w.optDouble("temp"); val t = Math.round(if (s.v("wunit") == "f") c * 9 / 5 + 32 else c)
        return "$t°  ${T(label(w.optInt("code")))}"
    }

    fun label(code: Int) = when (code) {
        0 -> "Clear"; 1, 2 -> "Partly cloudy"; 3 -> "Cloudy"; 45, 48 -> "Fog"
        in 51..57 -> "Drizzle"; in 61..67 -> "Rain"; in 71..77 -> "Snow"; in 80..82 -> "Showers"; 85, 86 -> "Snow showers"; in 95..99 -> "Thunderstorm"
        else -> ""
    }

    /** Called every few seconds while Shore is in front. Cheap reads every time; network work at most every 30 minutes. */
    fun poll(s: Shore) = worker.execute {
        val c = s.ctx
        val np = runCatching { JSONObject(NowPlayingService.info(c, s.on("clook"))) }.getOrNull()
        val now = System.currentTimeMillis()
        val slow = now - slowAt > 60_000
        var haJ: JSONObject? = null; var cal: String? = null; var head: String? = null; var evs: List<JSONObject>? = null
        if (slow) {
            slowAt = now
            if (s.on("aha")) haJ = runCatching { JSONObject(HomeAssistant.get(c).info()) }.getOrNull()
            if (s.on("ccal")) cal = runCatching { nextEvent(s) }.getOrNull()
            if (s.on("ccal") && s.on("cwidget")) evs = runCatching { upcoming(s) }.getOrNull()
            if (s.on("cnews")) runCatching { News.get(c).refresh(newsFeed(s), false) }
        }
        // One headline at a time, the next every 20 seconds (NEWS_EVERY); the cache is a cheap read.
        if (s.on("cnews")) head = runCatching { headlines(s).let { l -> if (l.isEmpty()) "" else l[((now / 20_000) % l.size).toInt()] } }.getOrNull()
        else head = ""
        val wn = if (s.on("cwatch") && s.v("layout") != "list" && now - watchAt > 15_000) { watchAt = now; runCatching { watchList(s) }.getOrNull() } else null
        val place = s.phone?.place().orEmpty()
        if (s.on("cweather") && (now - weatherAt > 30 * 60_000 || place != weatherPlace)) {
            weatherAt = now; weatherPlace = place
            runCatching { fetchWeather(place) }.getOrNull()?.let { w -> s.post { weather = w } }
        }
        s.post {
            if (np != null && np.toString() != playing.toString()) {
                if (playing.optBoolean("playing") && !np.optBoolean("playing") && playing.optString("pkg").isNotEmpty()) pausedUntil = now + 600_000
                if (np.optBoolean("playing")) pausedUntil = 0L
                playing = np
            }
            haJ?.let { ha = it }; cal?.let { calendar = it }; evs?.let { events = it }; head?.let { news = it }
            wn?.let { (allowed, items) -> watchAllowed = allowed; if (items != watch) watch = items }
        }
    }

    private fun watchList(s: Shore): Pair<Boolean, List<Watch>> {
        val o = JSONObject(WatchNext.get(s.ctx).list()); val a = o.optJSONArray("items") ?: org.json.JSONArray()
        val pkgRe = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
        return o.optBoolean("allowed") to (0 until a.length()).mapNotNull { n ->
            val it = a.optJSONObject(n) ?: return@mapNotNull null
            val id = it.optString("id"); val pkg = it.optString("pkg"); val left = it.optInt("left")
            if (!id.matches(Regex("\\d{1,18}")) || !pkg.matches(pkgRe)) return@mapNotNull null
            val time = if (left <= 0) "" else if (left >= 60) T("${left / 60} hr ${left % 60} min left") else T("$left min left")
            Watch(id, pkg, it.optString("title"), listOf(it.optString("sub"), time).filter { t -> t.isNotEmpty() }.joinToString(" · "),
                it.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f), it.optString("card").isNotEmpty())
        }
    }

    /** "Today 18:30 · Title", "Tomorrow · Title", "Monday 9:00 AM · Title" or "Now · Title" (eventWhen() in main.js). */
    private fun nextEvent(s: Shore): String {
        val addr = s.phone?.calendar().orEmpty(); if (addr.isEmpty()) return ""
        val o = JSONObject(CalendarFeed.get(s.ctx).next(addr)); if (!o.has("title") || o.optLong("start") <= 0) return ""
        return eventWhen(s, o.optLong("start"), o.optBoolean("allDay")) + " · " + o.optString("title")
    }

    private fun upcoming(s: Shore): List<JSONObject> {
        val addr = s.phone?.calendar().orEmpty(); if (addr.isEmpty()) return emptyList()
        val a = org.json.JSONArray(CalendarFeed.get(s.ctx).upcoming(addr))
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optLong("start") > 0 }
    }

    /** "Today 18:30", "Tomorrow", "Monday 9:00 AM" or "Now" (eventWhen() in main.js). */
    fun eventWhen(s: Shore, start: Long, allDay: Boolean): String {
        val now = System.currentTimeMillis()
        val d = Calendar.getInstance().apply { timeInMillis = start }; val today = Calendar.getInstance()
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        fun same(a: Calendar, b: Calendar) = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        val day = when { same(d, today) -> T("Today"); same(d, tomorrow) -> T("Tomorrow")
            else -> java.text.SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(start)) }
        return when {
            allDay -> day
            start <= now -> T("Now")
            s.v("cformat") == "24" -> day + " " + java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(start))
            else -> day + " " + java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(start))
        }
    }

    /** NEWS_OUTLETS in main.js: id to (short name, feed). Google News and the phone's own feed are not listed. */
    private val OUTLETS = mapOf(
        "bbc" to ("BBC News" to "https://feeds.bbci.co.uk/news/rss.xml"),
        "guardian" to ("The Guardian" to "https://www.theguardian.com/world/rss"),
        "npr" to ("NPR" to "https://feeds.npr.org/1001/rss.xml"),
        "aljazeera" to ("Al Jazeera" to "https://www.aljazeera.com/xml/rss/all.xml"),
        "tagesschau" to ("tagesschau" to "https://www.tagesschau.de/index~rss2.xml"),
        "spiegel" to ("DER SPIEGEL" to "https://www.spiegel.de/schlagzeilen/index.rss"),
        "zeit" to ("ZEIT ONLINE" to "https://newsfeed.zeit.de/index"),
        "dw" to ("DW" to "https://rss.dw.com/rdf/rss-de-all"),
        "lemonde" to ("Le Monde" to "https://www.lemonde.fr/rss/une.xml"),
        "franceinfo" to ("franceinfo" to "https://www.francetvinfo.fr/titres.rss"),
        "france24" to ("France 24" to "https://www.france24.com/fr/rss"),
        "elpais" to ("El País" to "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/portada"),
        "elmundo" to ("El Mundo" to "https://e00-elmundo.uecdn.es/elmundo/rss/portada.xml"),
        "bbcmundo" to ("BBC Mundo" to "https://feeds.bbci.co.uk/mundo/rss.xml"),
        "nos" to ("NOS" to "https://feeds.nos.nl/nosnieuwsalgemeen"),
        "nunl" to ("NU.nl" to "https://www.nu.nl/rss/Algemeen"),
        "tvn24" to ("TVN24" to "https://tvn24.pl/najnowsze.xml"),
        "rmf24" to ("RMF24" to "https://www.rmf24.pl/feed"),
        "pravda" to ("Українська правда" to "https://www.pravda.com.ua/rss/"),
        "bbcua" to ("BBC Україна" to "https://feeds.bbci.co.uk/ukrainian/rss.xml"),
        "ansa" to ("ANSA" to "https://www.ansa.it/sito/ansait_rss.xml"),
        "repubblica" to ("la Repubblica" to "https://www.repubblica.it/rss/homepage/rss2.0.xml"),
        "bbctr" to ("BBC News Türkçe" to "https://feeds.bbci.co.uk/turkce/rss.xml"),
        "dwtr" to ("DW Türkçe" to "https://rss.dw.com/rdf/rss-tur-all"))

    /** The feed News.java fetches, as newsFeed() in main.js: empty means Google News for the TV's language. */
    private fun newsFeed(s: Shore): String = OUTLETS[s.v("nsrc")]?.second ?: if (s.v("nsrc") == "phone") s.phone?.feed().orEmpty() else ""

    /** The cached headlines as "Source · Title", as addons/news.js: nothing from a previous source, nothing older than 36 hours. */
    private fun headlines(s: Shore): List<String> {
        val o = JSONObject(News.get(s.ctx).info())
        if (o.optString("feed") != newsFeed(s)) return emptyList()
        val a = o.optJSONArray("items") ?: return emptyList()
        val outlet = OUTLETS[s.v("nsrc")]?.first; val now = System.currentTimeMillis()
        return (0 until a.length()).mapNotNull { n ->
            val it = a.optJSONObject(n) ?: return@mapNotNull null
            val t = it.optString("t"); val d = it.optLong("d")
            if (t.isEmpty() || d > 0 && now - d > 36 * 3600_000L) return@mapNotNull null
            val src = outlet ?: it.optString("s").split(Regex(" [-|–:] ")).first()
            if (src.isEmpty()) t else "$src  ·  $t"
        }
    }

    private fun get(url: String): JSONObject? {
        val x = URL(url).openConnection() as HttpURLConnection
        x.connectTimeout = 8000; x.readTimeout = 8000
        return try { if (x.responseCode == 200) JSONObject(x.inputStream.bufferedReader().readText()) else null } finally { x.disconnect() }
    }

    /** Open-Meteo, as weather.js: the typed place (or the time zone's city), geocoded, then the current sky. */
    private fun fetchWeather(typed: String): JSONObject? {
        val zone = TimeZone.getDefault().id
        val city = zone.substringAfterLast('/').takeIf { zone.contains('/') && !Regex("^(UTC|GMT|Etc)").containsMatchIn(zone) && Regex("^[A-Za-z_-]+$").matches(it) }?.replace('_', ' ').orEmpty()
        val names = listOf(typed, typed.substringBefore(','), city).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        for (n in names) {
            val geo = get("https://geocoding-api.open-meteo.com/v1/search?count=1&format=json&language=${T.lang}&name=" + URLEncoder.encode(n, "UTF-8"))
            val hit = geo?.optJSONArray("results")?.optJSONObject(0) ?: continue
            val f = get("https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=3&timezone=auto&latitude=${hit.optDouble("latitude")}&longitude=${hit.optDouble("longitude")}")
            val cur = f?.optJSONObject("current") ?: return null
            // Today and the next two days, for the Widgets forecast (weather.js keeps the same).
            val d = f.optJSONObject("daily"); val days = org.json.JSONArray()
            val time = d?.optJSONArray("time"); val hi = d?.optJSONArray("temperature_2m_max"); val lo = d?.optJSONArray("temperature_2m_min"); val code = d?.optJSONArray("weather_code")
            if (time != null && hi != null && lo != null && code != null) for (n in 0 until minOf(3, time.length())) {
                if (hi.isNull(n) || lo.isNull(n)) continue
                days.put(JSONObject().put("date", time.optString(n)).put("code", code.optInt(n)).put("hi", hi.optDouble(n)).put("lo", lo.optDouble(n)))
            }
            return JSONObject().put("temp", cur.optDouble("temperature_2m")).put("code", cur.optInt("weather_code")).put("day", cur.optInt("is_day", 1)).put("days", days).put("at", System.currentTimeMillis())
        }
        return null
    }
}
