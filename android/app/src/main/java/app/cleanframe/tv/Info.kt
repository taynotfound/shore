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

    fun lines(s: Shore): List<String> {
        s.minute
        val out = mutableListOf<String>()
        val first = mutableListOf<String>()
        if (s.on("cdate")) first += DateFormat.getDateInstance(DateFormat.FULL, Locale.getDefault()).format(Date()).replace(Regex(",? \\d{4}$"), "")
        if (s.on("cweather")) weatherText(s)?.let { first += it }
        Ha.inside(s).takeIf { it.isNotEmpty() }?.let { first += it }
        if (first.isNotEmpty()) out += first.joinToString("  ·  ")
        if (s.on("cplaying") && playing(s)) {
            val t = playing.optString("title"); val a = playing.optString("artist")
            out += listOf(t, a).filter { it.isNotEmpty() }.joinToString(" · ")
        }
        if (s.on("ccal") && calendar.isNotEmpty()) out += calendar
        if (s.on("cnews") && news.isNotEmpty()) out += news
        return out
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
        var haJ: JSONObject? = null; var cal: String? = null; var head: String? = null
        if (slow) {
            slowAt = now
            if (s.on("aha")) haJ = runCatching { JSONObject(HomeAssistant.get(c).info()) }.getOrNull()
            if (s.on("ccal")) cal = runCatching { nextEvent(s) }.getOrNull()
            if (s.on("cnews")) head = runCatching { headline(s) }.getOrNull()
        }
        val wn = if (s.on("cwatch") && s.v("layout") != "list" && now - watchAt > 15_000) { watchAt = now; runCatching { watchList(s) }.getOrNull() } else null
        val place = s.phone?.place().orEmpty()
        if (s.on("cweather") && (now - weatherAt > 30 * 60_000 || place != weatherPlace)) {
            weatherAt = now; weatherPlace = place
            runCatching { fetchWeather(place) }.getOrNull()?.let { w -> s.post { weather = w } }
        }
        s.post {
            if (np != null && np.toString() != playing.toString()) playing = np
            haJ?.let { ha = it }; cal?.let { calendar = it }; head?.let { news = it }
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

    private fun nextEvent(s: Shore): String {
        val addr = s.phone?.calendar().orEmpty(); if (addr.isEmpty()) return ""
        val o = JSONObject(CalendarFeed.get(s.ctx).next(addr)); if (!o.has("title")) return ""
        val at = if (o.optBoolean("allDay")) "" else DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(o.optLong("start")))
        return listOf(at, o.optString("title")).filter { it.isNotEmpty() }.joinToString("  ")
    }

    private fun headline(s: Shore): String {
        val n = News.get(s.ctx)
        n.refresh(s.v("nsrc"), false)
        return JSONObject(n.info()).optJSONArray("items")?.optJSONObject(0)?.optString("title").orEmpty()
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
            val f = get("https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code,is_day&timezone=auto&latitude=${hit.optDouble("latitude")}&longitude=${hit.optDouble("longitude")}")
            val cur = f?.optJSONObject("current") ?: return null
            return JSONObject().put("temp", cur.optDouble("temperature_2m")).put("code", cur.optInt("weather_code")).put("day", cur.optInt("is_day", 1)).put("at", System.currentTimeMillis())
        }
        return null
    }
}
