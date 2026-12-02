package app.cleanframe.tv

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** One screen on the stack. Each owns its focus and answers remote keys itself, as the web stack did. */
abstract class Screen {
    /** left, right, up, down, ok, back, hold (long OK), or char:<c> from a keyboard. */
    abstract fun key(s: Shore, k: String)
    @Composable abstract fun Draw(s: Shore)
    /** A sheet hides Home behind one matte layer; overlays (messages) keep it visible. */
    open val sheet = true
    open fun closed(s: Shore) {}
}

/** Axes, values and their names, copied from main.js so stored preferences and the phone companion stay compatible. */
object Axes {
    val VALUES: Map<String, List<String>> = linkedMapOf(
        "bg" to listOf("dark", "light", "photo"), "layout" to listOf("list", "dock", "console", "stage"), "apps" to listOf("icons", "both", "text"),
        "controls" to listOf("icons", "both", "text"), "inputs" to listOf("front", "row"), "lstyle" to listOf("glass", "shelf"),
        "motion" to listOf("still", "drift"), "tweight" to listOf("auto", "light", "regular", "bold"), "tsize" to listOf("small", "default", "large"),
        "cformat" to listOf("12", "24"), "cdate" to listOf("off", "on"), "cweather" to listOf("off", "on"), "wunit" to listOf("c", "f"),
        "cplaying" to listOf("off", "on"), "cart" to listOf("off", "on"), "clook" to listOf("off", "on"), "saver" to listOf("off", "5", "10", "15"),
        "csize" to listOf("small", "medium", "large", "huge"), "cweight" to listOf("auto", "thin", "light", "regular", "bold"),
        "night" to listOf("off", "scheduled", "always"), "nhours" to listOf("20-7", "21-7", "22-6", "23-7"), "ndim" to listOf("soft", "medium", "strong"),
        "idle" to listOf("off", "1", "5"), "focus" to listOf("type", "glass"), "material" to listOf("soft", "frost", "tint"),
        "svsrc" to listOf("like", "every", "builtin"), "svlay" to listOf("mix", "single", "mosaic"), "svtime" to listOf("15", "30", "60"),
        "svmotion" to listOf("still", "drift"), "cpos" to listOf("left", "center"), "tint" to listOf("none", "warm", "cool", "rose", "green"),
        "dglass" to listOf("clear", "default", "solid"), "isize" to listOf("small", "default", "large"), "npdim" to listOf("none", "soft", "strong"),
        "svpos" to listOf("move", "fixed"), "istyle" to listOf("shore", "original", "mono"), "perf" to listOf("auto", "full", "balanced", "potato"),
        "font" to Fonts.names.keys.toList(),
        "nsrc" to listOf("google", "phone", "bbc", "guardian", "npr", "aljazeera", "tagesschau", "spiegel", "zeit", "dw", "lemonde", "franceinfo",
            "france24", "elpais", "elmundo", "bbcmundo", "nos", "nunl", "tvn24", "rmf24", "pravda", "bbcua", "ansa", "repubblica", "bbctr", "dwtr"))
    val TOGGLES = listOf("svphoto", "ncalm", "wfx", "cnews", "iask", "cdate", "cweather", "cplaying", "cart", "clook", "svclock", "svdate", "svmusic",
        "wicon", "cwave", "csec", "cwatch", "plyric", "pword", "pbeat", "crecent", "ccal", "cwidget", "pqueue", "ptrans", "aha", "aad", "glow", "sounds")
    val DEFAULTS: Map<String, String> = linkedMapOf(
        "bg" to "photo", "layout" to "dock", "apps" to "both", "controls" to "both", "inputs" to "front", "lstyle" to "glass", "motion" to "still",
        "tweight" to "auto", "tsize" to "default", "cformat" to "12", "cdate" to "off", "cweather" to "off",
        "wunit" to (if (Locale.getDefault().country in listOf("US", "LR", "MM")) "f" else "c"), "cplaying" to "on", "cart" to "on", "clook" to "on",
        "saver" to "10", "csize" to "small", "cweight" to "auto", "night" to "off", "nhours" to "22-6", "ndim" to "medium", "idle" to "off",
        "focus" to "glass", "material" to "soft", "font" to "manrope",
        "svphoto" to "off", "ncalm" to "off", "wfx" to "off", "cnews" to "off", "iask" to "on", "svsrc" to "like", "svlay" to "mix", "svtime" to "30",
        "svmotion" to "drift", "svclock" to "on", "svdate" to "on", "svmusic" to "on", "wicon" to "on", "cwave" to "on", "cpos" to "left", "csec" to "off",
        "tint" to "none", "dglass" to "default", "isize" to "default", "npdim" to "none", "svpos" to "move", "nsrc" to "google", "istyle" to "shore",
        "cwatch" to "on", "plyric" to "on", "pword" to "on", "pbeat" to "off", "crecent" to "on", "glow" to "off", "sounds" to "off", "ccal" to "off", "cwidget" to "off", "pqueue" to "on",
        "ptrans" to "off", "aha" to "off", "aad" to "off", "perf" to "auto")
    val NAMES = mapOf("bg" to "Background", "layout" to "Layout", "apps" to "Apps", "font" to "Font", "controls" to "Home controls", "inputs" to "Inputs",
        "motion" to "Motion", "tweight" to "Text weight", "tsize" to "App name size", "cformat" to "Format", "cdate" to "Date", "cweather" to "Weather",
        "wunit" to "Temperature", "cplaying" to "Now playing", "cart" to "Album art", "clook" to "Artist pictures", "saver" to "Screensaver",
        "csize" to "Clock size", "cweight" to "Clock weight", "night" to "Night mode", "nhours" to "Night hours", "ndim" to "Night dimming",
        "idle" to "Hide controls when idle", "focus" to "Focus", "material" to "Material", "svphoto" to "Photo title", "ncalm" to "Calmer photos at night",
        "wfx" to "Weather effects", "cnews" to "Headlines", "iask" to "Ask to switch", "svsrc" to "Screensaver photos", "svlay" to "Arrangement",
        "svtime" to "Each slide", "svmotion" to "Photo motion", "svclock" to "Clock", "svdate" to "Date and weather", "svmusic" to "Music",
        "wicon" to "Weather icon", "cwave" to "Level meter", "cpos" to "Clock position", "csec" to "Seconds", "tint" to "Accent", "dglass" to "App row glass",
        "isize" to "Icon size", "npdim" to "Album art dimming", "svpos" to "Clock on the screensaver", "nsrc" to "Source", "istyle" to "Icon style",
        "cwatch" to "Continue watching", "plyric" to "Lyrics", "pword" to "Word by word", "pbeat" to "Beat pulse", "crecent" to "Recently used", "glow" to "App colour glow", "sounds" to "Click sounds",
        "ccal" to "Calendar", "cwidget" to "Widgets", "pqueue" to "Up next", "ptrans" to "Translate lyrics", "aha" to "Home Assistant",
        "aad" to "Pi-hole and AdGuard", "perf" to "Performance")
    val VALUE_NAMES = mapOf("dark" to "Dark", "light" to "Light", "photo" to "Photo", "list" to "List", "dock" to "Dock", "console" to "Console", "stage" to "Stage", "shelf" to "Shelf", "type" to "Type",
        "glass" to "Glass", "soft" to "Soft", "frost" to "Frost", "tint" to "Clear tint", "icons" to "Icons", "both" to "Both", "text" to "Text",
        "front" to "First in Home", "row" to "Own row", "still" to "Still", "drift" to "Drift", "auto" to "Auto", "thin" to "Thin", "regular" to "Regular",
        "bold" to "Bold", "small" to "Small", "default" to "Default", "large" to "Large", "medium" to "Medium", "huge" to "Huge", "12" to "12-hour",
        "24" to "24-hour", "on" to "Show", "off" to "Off", "scheduled" to "Timed", "always" to "Always", "strong" to "Strong", "20-7" to "20–07",
        "21-7" to "21–07", "22-6" to "22–06", "23-7" to "23–07", "1" to "After 1 min", "5" to "After 5 min", "10" to "After 10 min",
        "15" to "After 15 min", "c" to "°C", "f" to "°F", "like" to "Like Home", "every" to "Everything", "builtin" to "Built-in", "mix" to "Mixed",
        "single" to "One photo", "mosaic" to "Mosaics", "left" to "Left", "center" to "Centred", "none" to "None", "warm" to "Warm", "cool" to "Cool",
        "rose" to "Rose", "green" to "Green", "clear" to "Clear", "solid" to "Solid", "move" to "Moving", "fixed" to "Fixed", "shore" to "Shore",
        "original" to "Original", "mono" to "Monochrome", "full" to "High end", "balanced" to "Balanced", "potato" to "Potato",
        "google" to "Google News", "phone" to "Your own feed")
    val SLIDE = mapOf("15" to "15 s", "30" to "30 s", "60" to "1 min")

    fun valueName(axis: String, v: String): String = when {
        axis == "font" -> Fonts.names[v] ?: v
        axis == "svtime" -> SLIDE[v] ?: v
        axis == "saver" && v != "off" -> "After $v min"
        axis in TOGGLES && v == "on" -> NAMES[axis] ?: v
        else -> VALUE_NAMES[v] ?: v
    }
}

/**
 * Themes: one press sets several Look settings. Nothing new is stored: a theme counts as chosen while all its settings match.
 * Console is inspired by the Switch-style theme of axon-launcher (github.com/axon05/axon-launcher); no code or artwork is taken from it.
 */
object Themes {
    private val base = mapOf("bg" to "photo", "layout" to "dock", "lstyle" to "glass", "focus" to "glass", "material" to "soft", "tint" to "none",
        "font" to "manrope", "apps" to "both", "controls" to "both", "cpos" to "left", "csize" to "small", "cweight" to "auto")
    val ALL = listOf(
        Triple("shore", "Shore", base),
        Triple("console", "Console", base + mapOf("bg" to "dark", "cweather" to "on", "layout" to "console", "tint" to "cool", "font" to "inter", "apps" to "icons", "controls" to "icons")),
        Triple("consolelight", "Console light", base + mapOf("bg" to "light", "cweather" to "on", "layout" to "console", "tint" to "cool", "font" to "inter", "apps" to "icons", "controls" to "icons")),
        Triple("stage", "Stage", base + mapOf("bg" to "dark", "cweather" to "on", "layout" to "stage", "material" to "frost", "font" to "sora", "apps" to "icons", "controls" to "icons")),
        Triple("cinema", "Cinema", base + mapOf("lstyle" to "shelf", "material" to "frost", "font" to "outfit", "controls" to "icons")),
        Triple("paper", "Paper", base + mapOf("bg" to "light", "layout" to "list", "focus" to "type", "tint" to "warm", "font" to "newsreader", "apps" to "text", "controls" to "text", "csize" to "large")),
        Triple("midnight", "Midnight", base + mapOf("bg" to "dark", "tint" to "cool", "font" to "spacegrotesk", "apps" to "icons", "controls" to "icons", "cpos" to "center", "csize" to "huge", "cweight" to "thin")))
    val NOTES = mapOf("shore" to "Your wallpaper behind a glass Dock", "console" to "Big square tiles and round buttons, like a games console", "consolelight" to "The same, light and bright",
        "stage" to "A row of tiles over each app’s picks, like a games console",
        "cinema" to "Each app’s picks fill the screen", "paper" to "Light and quiet, in a serif", "midnight" to "Dark, with a huge thin clock")
    fun current(s: Shore): String? = ALL.firstOrNull { (_, _, m) -> m.all { (k, v) -> s.v(k) == v } }?.first
    fun apply(s: Shore, id: String) { ALL.firstOrNull { it.first == id }?.let { s.look = s.look + it.third; s.save() } }
}

/** Rotation modes (MODES in main.js). */
val MODES = listOf("fixed" to "Fixed", "open" to "Each time Home opens", "5" to "Every 5 minutes", "15" to "Every 15 minutes",
    "30" to "Every 30 minutes", "60" to "Every hour", "day" to "Once a day", "tod" to "By time of day")

/** Parental lock: a hashed four-digit PIN. */
data class Lock(val pin: String = "", val settings: Boolean = false, val apps: List<String> = emptyList(), val limits: Map<String, Int> = emptyMap())

typealias PhoneLink = app.cleanframe.tv.Companion

/** Parts of the day for By time of day: id, name, first hour. */
val PARTS = listOf(Triple("morning", "Morning", 5), Triple("day", "Day", 11), Triple("evening", "Evening", 17), Triple("night", "Night", 21))

data class Folder(val name: String, val apps: List<String>)

class Shore(val ctx: Context, val bridge: DeviceBridge, val online: OnlineWallpapers?, val phone: PhoneLink?) {
    companion object {
        const val KEY = "cleanframe.home.v1"; const val CAP = 9; const val FOLDER_CAP = 12
        val FOLDER_ID = Regex("^folder-\\d{1,2}$")
        val SAFE_ID = Regex("^[A-Za-z0-9._:/$-]{1,200}$")
        fun pinHash(pin: String): String {
            var h = 0x811c9dc5.toInt()
            for (ch in "shore:$pin") { h = h xor ch.code; h += (h shl 1) + (h shl 4) + (h shl 7) + (h shl 8) + (h shl 24) }
            return "%08x".format(h.toLong() and 0xffffffffL)
        }
    }

    val prefs = ctx.getSharedPreferences("shore_native", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    fun post(r: () -> Unit) { main.post(r) }

    // ---------- Saved preferences (S.c) ----------
    var look by mutableStateOf(Axes.DEFAULTS)
    var home by mutableStateOf(Catalog.PRIMARY)
    /** Folders on Home: "folder-N" sits in home like an app and holds up to twelve apps that are then not on Home themselves. */
    var folders by mutableStateOf(mapOf<String, Folder>())
    var recent by mutableStateOf(listOf<String>())   // recently removed from Home
    var used by mutableStateOf(listOf<String>())     // recently opened
    var lastApp by mutableStateOf("")
    var wall by mutableStateOf("misty")
    /** By time of day: a pinned photo per part (morning, day, evening, night); missing parts pick from the rotation. */
    var wallFor by mutableStateOf(mapOf<String, String>())
    var mode by mutableStateOf("fixed")
    var source by mutableStateOf("builtin")
    var fav by mutableStateOf(listOf<String>())
    var hide by mutableStateOf(listOf<String>())
    var hidein by mutableStateOf(listOf<String>())
    var iconFor by mutableStateOf(mapOf<String, String>())
    var nameFor by mutableStateOf(mapOf<String, String>())
    var lock by mutableStateOf(Lock())
    var kids by mutableStateOf(prefs.getBoolean("kids", false))
    var kidsApps by mutableStateOf((prefs.getStringSet("kidsApps", null) ?: emptySet()).toList())
    var ipack by mutableStateOf("")
    private var extra = JSONObject() // keys this build does not use, kept so a later web build still finds them

    // ---------- Runtime ----------
    var apps by mutableStateOf(listOf<AppEntry>())       // every app Home knows: saved records, installed, inputs
    var installed by mutableStateOf(listOf<AppEntry>())  // the catalogue as read from the TV
    var catalogError by mutableStateOf(false)
    var inputs by mutableStateOf(listOf<AppEntry>())
    var walls by mutableStateOf(listOf<Wall>())
    var minute by mutableLongStateOf(System.currentTimeMillis())
    /** The name on Console and Stage: picked once from the TV's Google accounts (the part before @), kept on this TV only. */
    var profile by mutableStateOf(prefs.getString("profile", "") ?: "")
    fun pickProfile(account: String) {
        profile = account.substringBefore('@').split('.', '_', '-').filter { it.isNotEmpty() }.joinToString(" ") { it.replaceFirstChar(Char::titlecase) }.take(40)
        prefs.edit().putString("profile", profile).apply()
    }
    var note by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    /** Hide controls when idle: only the clock and wallpaper stay; the first key brings the rest back. */
    var idleHidden by mutableStateOf(false)
    /** Bumped when something read through the bridge changes (remote keys, updates), so open pages read again. */
    var poke by mutableIntStateOf(0)
    var remoteLearning by mutableStateOf(false)
    var remoteMissed by mutableStateOf(false)
    private val learnTimeout = Runnable { remoteLearning = false; remoteMissed = true; poke++ }
    fun remoteLearn() {
        remoteMissed = false
        remoteLearning = bridge.remoteLearn(true)
        main.removeCallbacks(learnTimeout); if (remoteLearning) main.postDelayed(learnTimeout, 20_500)
    }
    /** A key arrived while learning: choose what it does. */
    fun remoteLearned(code: Int, name: String) {
        main.removeCallbacks(learnTimeout); remoteLearning = false; remoteMissed = false; poke++
        if ((top as? DetailScreen)?.group == "remote") push(DetailScreen("remotepick", part = "$code|$name"))
    }
    /** Screen time: limits by package for ScreenTime.java (syncLimits in main.js). */
    fun syncLimits() { bridge.screenLimits(JSONObject(lock.limits.mapNotNull { (id, m) -> app(id)?.takeIf { !it.input && it.pkg.isNotEmpty() }?.let { it.pkg to m } }.toMap() as Map<*, *>).toString()) }
    var unlocked = false
    var unlockedApp = ""
    var tick by mutableIntStateOf(0)                    // bumped when native services report changes
    val stack = mutableStateListOf<Screen>()
    val fonts: List<String> = Fonts.available(ctx)

    fun v(axis: String) = look[axis] ?: Axes.DEFAULTS[axis] ?: ""
    /** The chosen face applies to Home's names, clock and controls; Settings and panels keep Manrope. */
    fun homeFamily() = Fonts.family(ctx, v("font"))
    /** Text weight (tweight): .tw-light / .tw-regular / .tw-bold in style.css override the face's own weight. */
    fun textWeight(base: Int) = when (v("tweight")) { "light" -> 300; "regular" -> 400; "bold" -> 700; else -> base }
    fun on(axis: String) = v(axis) == "on"
    val shelf get() = v("layout") == "dock" && v("lstyle") == "shelf" || v("layout") == "stage"
    val photo get() = v("bg") == "photo"
    val ink get() = if (v("bg") == "light") Ink.Light else Ink.Dark
    fun materialApplies() = photo && (v("layout") == "dock" || v("focus") == "glass")
    val tier: String get() = v("perf").let { if (it != "auto") it else autoTier() }
    val potato get() = tier == "potato"
    val calm get() = tier != "full"

    /** Auto starts from what the TV reports, as main.js does from navigator hints. */
    private fun autoTier(): String {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val gb = mi.totalMem / 1e9; val cores = Runtime.getRuntime().availableProcessors()
        return if (gb <= 1.1) "potato" else if (gb <= 2.1 || cores <= 2) "balanced" else "full"
    }

    fun app(id: String): AppEntry? = folders[id]?.let { AppEntry(id, "", it.name, folder = true) }
        ?: apps.firstOrNull { it.id == id } ?: inputs.firstOrNull { it.id == id }
    fun wallOf(id: String = wall): Wall = walls.firstOrNull { it.id == id } ?: walls.firstOrNull() ?: Wall("misty", "Misty coast",
        "assets/wallpapers/misty.jpg", "assets/wallpapers/misty-thumb.jpg", "light", .2f, false, "", "")
    fun nameOf(a: AppEntry) = nameFor[a.id] ?: a.name

    /** Home as browsed: saved apps, then switched-on inputs when they go first. */
    val visibleHome: List<String> get() {
        if (kids) return home.flatMap { folders[it]?.apps ?: listOf(it) }.filter { it in kidsApps && app(it) != null } // folders open up in Kids mode
        val ins = inputs.filter { it.state == 0 && it.id !in hidein }.map { it.id }
        val apps = home.filter { app(it) != null }
        return (if (v("inputs") == "front" || v("layout") != "dock") ins + apps else apps) + recentApps
    }
    /** Continue watching: one row under the Dock for every app (Shelf shows them per app). */
    val watchRow get() = !kids && on("cwatch") && v("layout") == "dock" && !shelf && Info.watch.isNotEmpty()
    /** Shelf: the focused app's Continue watching, then what is trending on it. Dock: one row for every app. */
    fun recsFor(id: String?): Info.Shelf? {
        if (watchRow) return Info.Shelf("", Info.watch.map { Info.Rec(it.title, it.sub, if (it.card) "wn:${it.id}" else "", "", "", it.progress, it.id) })
        if (!shelf) return null
        val pkg = app(id ?: return null)?.takeIf { !it.input }?.pkg?.takeIf { it.isNotEmpty() } ?: return null
        val w = if (on("cwatch")) Info.watch.filter { it.pkg == pkg }.map { Info.Rec(it.title, it.sub, if (it.card) "wn:${it.id}" else "", "", "", it.progress, it.id) } else emptyList()
        val e = Info.shelf[pkg]
        val items = w + (e?.items ?: emptyList())
        return if (items.isEmpty()) null else Info.Shelf(e?.service ?: "", items)
    }
    /** Stable layout: the Dock moves up once any Home app has recommendations, not per focused app. */
    val shelfLifted get() = watchRow || shelf && visibleHome.any { recsFor(it) != null }
    /** Recently used: up to three apps opened lately that aren't on Home, after Home's in the Dock. */
    val recentApps: List<String> get() = if (v("crecent") != "on" || v("layout") != "dock" || shelf) emptyList()
        else used.filter { id -> app(id)?.input == false && id !in home }.take(3)
    val inputRow: List<String> get() = if (v("inputs") == "row" && v("layout") == "dock") inputs.filter { it.state == 0 && it.id !in hidein }.map { it.id } else emptyList()

    // ---------- Load, clean and save (load/clean/serialise in main.js) ----------
    fun load() {
        T.load(ctx)
        walls = Catalog.bundled(ctx) + (online?.let { Catalog.parse(JSONArray(it.entries()), true) } ?: emptyList())
        apps = Catalog.PRIMARY.map { AppEntry(it, Catalog.PACKAGES[it] ?: "", Catalog.BRAND_NAMES.getValue(it), it) }
        val raw = prefs.getString(KEY, null)
        clean(raw?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject())
        source = online?.source()?.takeIf { it != "off" } ?: "builtin"
    }

    val migrated get() = prefs.contains(KEY) || prefs.getBoolean("migrated", false)
    fun markMigrated() = prefs.edit().putBoolean("migrated", true).apply()

    private fun strs(a: JSONArray?, max: Int = 300) = (0 until (a?.length() ?: 0)).map { a!!.optString(it) }
        .filter { SAFE_ID.matches(it) }.distinct().take(max)

    fun clean(s: JSONObject) {
        val modern = s.optJSONObject("look") ?: s
        val legacyList = s.optString("theme") == "list"
        extra = s
        val l = LinkedHashMap<String, String>()
        for ((axis, def) in Axes.DEFAULTS) {
            val values = Axes.VALUES[axis] ?: listOf("off", "on")
            val legacy = when (axis) { "bg" -> if (legacyList) "dark" else def; "layout" -> if (legacyList) "list" else def
                "apps" -> if (legacyList) "text" else def; "focus" -> if (legacyList) "type" else def; else -> def }
            val got = modern.optString(axis).lowercase()
            l[axis] = values.firstOrNull { it.lowercase() == got } ?: legacy
        }
        if (l["font"] !in fonts) l["font"] = "manrope"
        look = l
        val records = s.optJSONArray("appRecords")
        val known = apps.toMutableList()
        for (i in 0 until minOf(records?.length() ?: 0, 256)) {
            val r = records!!.optJSONObject(i) ?: continue
            val id = r.optString("id"); val pkg = r.optString("appId"); val name = r.optString("name").trim()
            if (!SAFE_ID.matches(id) || !SAFE_ID.matches(pkg) || name.isEmpty() || known.any { it.id == id }) continue
            known += AppEntry(id, pkg, name.take(160), r.optString("brand").takeIf { it in Catalog.BRAND_NAMES } ?: "")
        }
        val fo = LinkedHashMap<String, Folder>()
        s.optJSONObject("folders")?.let { o -> o.keys().forEach { k ->
            val f = o.optJSONObject(k); val name = f?.optString("name")?.trim()?.take(30).orEmpty()
            val list = strs(f?.optJSONArray("apps"), FOLDER_CAP).filter { id -> known.any { it.id == id } && fo.values.none { id in it.apps } }
            if (FOLDER_ID.matches(k) && fo.size < CAP && name.isNotEmpty() && list.isNotEmpty()) fo[k] = Folder(name, list)
        } }
        val h = mutableListOf<String>()
        for (raw in strs(s.optJSONArray("home") ?: s.optJSONArray("dock"))) {
            val id = Catalog.TIZEN[raw] ?: raw
            if (h.size >= CAP || id in h) continue
            if (id in fo) { h += id; continue }
            if (known.none { it.id == id } && id.indexOf('.') > 0) known += AppEntry(id, id, id.substringAfterLast('.'), Catalog.brandOf(id))
            if (known.any { it.id == id }) h += id
        }
        apps = known
        folders = fo.filterKeys { it in h }
        home = h.filter { id -> folders.values.none { id in it.apps } }.ifEmpty { Catalog.PRIMARY }
        recent = strs(s.optJSONArray("recent")).filter { it !in home && known.any { a -> a.id == it } }.take(5)
        used = strs(s.optJSONArray("used")).take(8)
        lastApp = s.optString("lastApp").takeIf { it in home } ?: home.first()
        wall = (modern.optString("wall").ifEmpty { s.optString("wallpaper") }).takeIf { id -> walls.any { it.id == id } } ?: walls.first().id
        mode = s.optString("mode").takeIf { m -> MODES.any { it.first == m } } ?: "fixed"
        fav = strs(s.optJSONArray("fav")); hide = strs(s.optJSONArray("hide")); hidein = strs(s.optJSONArray("hidein"))
        iconFor = map(s.optJSONObject("iconFor")) { Regex("^(own|mono|mark:[a-z0-9-]{1,40})$").matches(it) }
        nameFor = map(s.optJSONObject("nameFor")) { it.isNotBlank() }.mapValues { it.value.trim().take(40) }
        wallFor = map(s.optJSONObject("wallFor")) { id -> walls.any { it.id == id } }.filterKeys { it in PARTS.map { p -> p.first } }
        ipack = modern.optString("ipack").takeIf { Catalog.PKG_RE.matches(it) } ?: ""
        val lk = s.optJSONObject("lock")
        val pin = lk?.optString("pin")?.takeIf { Regex("^[0-9a-f]{8}$").matches(it) } ?: ""
        lock = Lock(pin, pin.isNotEmpty() && lk?.optBoolean("settings") == true, if (pin.isEmpty()) emptyList() else strs(lk?.optJSONArray("apps")),
            if (pin.isEmpty()) emptyMap() else map(lk?.optJSONObject("limits")) { it.toIntOrNull() in listOf(30, 60, 90, 120, 180) }.mapValues { it.value.toInt() })
    }

    private fun map(o: JSONObject?, ok: (String) -> Boolean): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        o?.keys()?.forEach { k -> val v = o.optString(k); if (SAFE_ID.matches(k) && ok(v) && out.size < 300) out[k] = v }
        return out
    }

    fun serialise(): JSONObject {
        val o = JSONObject(extra.toString())
        val lk = JSONObject(look as Map<*, *>).put("wall", wall).put("ipack", ipack)
        o.put("version", 2).put("look", lk).put("home", JSONArray(home)).put("dock", JSONArray(home)).put("wallpaper", wall)
            .put("theme", if (v("layout") == "list") "list" else "shore").put("recent", JSONArray(recent)).put("used", JSONArray(used))
            .put("lastApp", lastApp).put("mode", mode).put("source", source).put("fav", JSONArray(fav)).put("hide", JSONArray(hide))
            .put("folders", JSONObject().also { o -> folders.forEach { (k, f) -> o.put(k, JSONObject().put("name", f.name).put("apps", JSONArray(f.apps))) } })
            .put("hidein", JSONArray(hidein)).put("iconFor", JSONObject(iconFor as Map<*, *>)).put("nameFor", JSONObject(nameFor as Map<*, *>)).put("wallFor", JSONObject(wallFor as Map<*, *>))
            .put("ipack", ipack).put("lock", JSONObject().put("pin", lock.pin).put("settings", lock.settings).put("apps", JSONArray(lock.apps))
                .put("limits", JSONObject(lock.limits as Map<*, *>)))
        look.forEach { (k, v) -> o.put(k, v) }
        val recs = JSONArray()
        (home + recent + folders.values.flatMap { it.apps }).distinct().mapNotNull { app(it) }.filter { it.id !in Catalog.PRIMARY && !it.input && !it.folder }
            .forEach { recs.put(JSONObject().put("id", it.id).put("appId", it.pkg).put("name", it.name).put("brand", it.brand).put("icon", "")) }
        return o.put("appRecords", recs)
    }

    /** Writes everything at once; a failed write keeps the shown state and says so. */
    fun save(): Boolean {
        val ok = prefs.edit().putString(KEY, serialise().toString()).commit()
        error = if (ok) null else "Couldn’t save this change."
        publishCompanion()
        return ok
    }

    fun set(axis: String, value: String) {
        if (axis == "layout" && value == "shelf") { look = look + ("layout" to "dock") + ("lstyle" to "shelf"); save(); return }
        if (axis == "layout") { look = look + ("layout" to value) + ("lstyle" to "glass"); save(); return }
        if (axis == "mode") { mode = value; rotatedAt = System.currentTimeMillis(); save(); return }
        if (axis == "wall") { pickWall(value); return }
        val values = Axes.VALUES[axis] ?: if (axis in Axes.TOGGLES) listOf("off", "on") else return
        if (value !in values || look[axis] == value) return
        look = look + (axis to value)
        when (axis) {
            "aha" -> HomeAssistant.get(ctx).setEnabled(value == "on")
            "aad" -> AdBlock.get(ctx).setEnabled(value == "on")
        }
        save()
    }

    fun toggle(axis: String) = set(axis, if (on(axis)) "off" else "on")

    fun pickWall(id: String) {
        if (walls.none { it.id == id }) return
        wall = id; rotatedAt = System.currentTimeMillis()
        if (v("bg") != "photo") look = look + ("bg" to "photo")
        phone?.setWallpaper(id)
        save()
    }

    // ---------- Home membership (homeAdd/homeRemove/homeMove) ----------
    fun homeAdd(id: String, at: Int = -1): Boolean {
        if (id in home) return false
        folderOf(id)?.let { takeOut(id); return id in home }
        if (home.size >= CAP) { error = "Home holds nine apps. Remove one first."; return false }
        val h = home.toMutableList(); h.add(if (at in 0..h.size) at else h.size, id)
        home = h; recent = recent - id; return save()
    }
    fun homeRemove(id: String): Boolean {
        if (home.size <= 1) { error = "Home needs one app"; return false }
        if (id in folders) { home = home - id; folders = folders - id; if (lastApp == id) lastApp = home.first(); return save() } // its apps stay installed
        home = home - id; recent = (listOf(id) + (recent - id)).take(5)
        if (lastApp == id) lastApp = home.first()
        return save()
    }
    fun homeMove(order: List<String>): Boolean {
        // An app placed on Home leaves its folder; a folder taken off Home goes away.
        folders = folders.filterKeys { it in order }.mapValues { (_, f) -> f.copy(apps = f.apps - order.toSet()) }.filterValues { it.apps.isNotEmpty() }
        home = order.filter { !FOLDER_ID.matches(it) || it in folders }.ifEmpty { home }; return save()
    }

    // ---------- Folders ----------
    fun folderOf(id: String) = folders.entries.firstOrNull { id in it.value.apps }?.key

    /** Puts a Home app into a folder, or into a new one with this name in the app's place. */
    fun moveToFolder(id: String, folder: String?, newName: String = ""): Boolean {
        if (id in folders || app(id)?.input != false) return false
        if (folder != null) {
            val f = folders[folder] ?: return false
            if (f.apps.size >= FOLDER_CAP) { error = "A folder holds twelve apps."; return false }
            folders = folders + (folder to f.copy(apps = f.apps + id))
            home = home - id
        } else {
            val fid = (1..99).map { "folder-$it" }.first { it !in folders }
            folders = folders + (fid to Folder(newName.ifEmpty { "Folder" }, listOf(id)))
            home = if (id in home) home.map { if (it == id) fid else it } else if (home.size < CAP) home + fid else { error = "Home holds nine apps. Remove one first."; folders = folders - fid; return false }
        }
        recent = recent - id; if (lastApp == id) lastApp = home.first()
        return save()
    }

    /** Takes an app out of its folder, back onto Home after the folder when there is room. An empty folder goes away. */
    fun takeOut(id: String): Boolean {
        val fid = folderOf(id) ?: return false; val f = folders.getValue(fid)
        val rest = f.apps - id
        folders = if (rest.isEmpty()) folders - fid else folders + (fid to f.copy(apps = rest))
        val at = home.indexOf(fid)
        home = when {
            rest.isEmpty() -> home.map { if (it == fid) id else it }
            home.size < CAP -> home.toMutableList().also { it.add(at + 1, id) }
            else -> { note = "Home is full, so it stays in All apps."; home }
        }
        return save()
    }

    fun renameFolder(fid: String, name: String) { folders[fid]?.let { folders = folders + (fid to it.copy(name = name)); save() } }

    /** Ungroup: the apps go back onto Home in the folder's place, as many as fit. */
    fun ungroup(fid: String) {
        val f = folders[fid] ?: return; val at = home.indexOf(fid)
        val room = CAP - (home.size - 1)
        home = home.toMutableList().also { it.removeAt(at); it.addAll(at, f.apps.take(room)) }
        folders = folders - fid
        if (f.apps.size > room) note = "Home is full, so some apps stay in All apps."
        save()
    }

    // ---------- Catalogue ----------
    fun refreshApps() {
        Thread {
            val list = runCatching { JSONArray(bridge.apps()) }.getOrNull()
            val ins = runCatching { JSONArray(bridge.inputs()) }.getOrNull()
            main.post {
                if (list == null) { catalogError = true; return@post }
                catalogError = false
                val found = (0 until list.length()).map { list.getJSONObject(it) }.map { o ->
                    val pkg = o.optString("appId"); val brand = Catalog.brandOf(pkg)
                    AppEntry(if (brand.isNotEmpty()) brand else pkg, pkg, o.optString("name", pkg), brand)
                }.sortedWith(compareBy({ Catalog.ORDER.indexOf(it.brand).let { r -> if (r < 0) 99 else r } }, { it.name.lowercase() }))
                installed = found.sortedBy { it.name.lowercase() }
                // An app that was installed before and is gone now leaves Home and Recent; never-installed defaults stay.
                val now = found.map { it.pkg }.toSet()
                val gone = (prefs.getStringSet("seen", null) ?: now) - now
                prefs.edit().putStringSet("seen", now).apply()
                if (gone.isNotEmpty()) {
                    val ids = apps.filter { it.pkg in gone }.map { it.id }.toSet() + gone
                    val h = home.filter { it !in ids }
                    if (h.isNotEmpty() && h.size != home.size) home = h
                    recent = recent.filter { it !in ids }; used = used.filter { it !in ids }
                    if (lastApp in ids) lastApp = home.first()
                    apps = apps.filter { it.pkg !in gone }
                    save()
                }
                val merged = apps.associateBy { it.id }.toMutableMap()
                found.forEach { merged[it.id] = it.copy(name = it.name) }
                apps = merged.values.toList()
                inputs = ins?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map {
                    AppEntry(it.optString("id"), "", it.optString("name"), "hdmi", true, it.optInt("state", 2))
                } } ?: emptyList()
            }
        }.start()
    }

    fun installed(id: String) = installed.any { it.id == id }

    /** Launches through the lock and Recently used, like launch() in main.js. */
    fun launch(id: String) {
        val a = app(id) ?: return
        if (a.folder) { push(FolderScreen(id)); return }
        if (!Kids.allowed(this, id)) { error = T("Not in Kids mode"); return }
        if (id in lock.apps && lock.pin.isNotEmpty() && unlockedApp != id) { push(PinScreen(nameOf(a)) { unlockedApp = id; launch(id) }); return }
        unlockedApp = ""
        if (id in home) lastApp = id
        if (!a.input) used = (listOf(id) + (used - id)).take(8)
        save()
        val ok = when {
            a.input -> bridge.openInput(a.id)
            a.pkg.isNotEmpty() && bridge.launch(a.pkg) -> true
            else -> Catalog.FALLBACK[a.brand]?.let { bridge.launch(it) } ?: false
        }
        if (!ok) error = if (a.input) "This input could not be opened." else "This app isn’t installed on this TV."
    }

    fun guarded(then: () -> Unit) {
        if (lock.pin.isNotEmpty() && (lock.settings || kids) && !unlocked) push(PinScreen("Settings") { unlocked = true; then() }) else then()
    }

    // ---------- Navigation ----------
    fun push(s: Screen) { stack.add(s); note = null }
    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.size - 1).closed(this); error = null; note = null
        if (stack.size == 1) { if (remoteLearning) { remoteLearning = false; bridge.remoteLearn(false) }; applyPart() }
    }
    fun goHome() { while (stack.size > 1) pop() }
    val top get() = stack.last()
    fun key(k: String) {
        lastKey = System.currentTimeMillis()
        if (idleHidden) { idleHidden = false; return }
        Clicks.play(this, k)
        top.key(this, k)
    }
    /** Shore came up because an app's daily time ran out (ScreenTime.java sent it here). */
    fun checkTimesUp() {
        val pkg = bridge.screenTimesUp(); if (pkg.isNullOrEmpty()) return
        val a = installed.firstOrNull { it.pkg == pkg } ?: return
        goHome()
        push(MessageScreen(T("Time’s up for") + " " + nameOf(a), T("That’s today’s screen time for this app.") + " " + T("More time needs the PIN."), listOf(
            "OK" to { _: Shore -> }, "More time" to { s: Shore -> s.push(PinScreen(s.nameOf(a)) { s.bridge.screenExtend(pkg, 30); s.unlockedApp = a.id; s.launch(a.id) }) })))
    }
    /** What's new: the release notes of the version just installed, once, over Home. */
    fun checkWhatsNew() {
        if (stack.size > 1) return
        val n = runCatching { org.json.JSONObject(bridge.updateNotes()) }.getOrNull() ?: return
        val items = n.optJSONArray("items") ?: return
        if (!n.optBoolean("pending") || items.length() == 0) return
        bridge.updateNotesSeen()
        push(WhatsNewScreen(n.optString("version"), n.optString("title"), (0 until items.length()).map { items.optString(it) }))
    }
    /** A new version: asked once per version, over Home, when updates are checked automatically. Self-built copies are told in Settings only. */
    fun checkUpdate() {
        if (stack.size > 1 || idleHidden) return
        val u = runCatching { org.json.JSONObject(bridge.updateInfo()) }.getOrNull() ?: return
        val latest = u.optString("latest")
        if (u.optString("status") !in listOf("available", "ready") || u.optBoolean("personal") || !u.optBoolean("auto") || latest.isEmpty()) return
        if (prefs.getString("askedUpdate", "") == latest) return
        prefs.edit().putString("askedUpdate", latest).apply()
        push(MessageScreen(T("Shore $latest is out"), u.optString("title").ifEmpty { T("An update is ready. Android asks you to confirm, and your settings and photos stay.") }, listOf(
            "Update" to { s: Shore -> s.bridge.updateInstall(); s.push(DetailScreen("updates")) }, "Later" to { _: Shore -> })))
    }

    /** Support Shore: three times at most (after 2 weeks, 2 months and 5 months of use), never in the first days, then never again. */
    fun checkNudge() {
        if (stack.size > 1 || idleHidden || System.currentTimeMillis() - lastKey < 10_000) return
        val first = prefs.getLong("firstUse", 0L).takeIf { it > 0 } ?: System.currentTimeMillis().also { prefs.edit().putLong("firstUse", it).apply() }
        val shown = prefs.getInt("nudges", 0); val days = (System.currentTimeMillis() - first) / 86_400_000L
        if (shown >= 3 || days < longArrayOf(14, 60, 150)[shown]) return
        prefs.edit().putInt("nudges", shown + 1).apply()
        supportShore(this, "Shore")
    }
    var lastKey = System.currentTimeMillis()

    // ---------- Rotation: counts only visible Photo Home time ----------
    var rotatedAt = System.currentTimeMillis()
    private var homeVisibleMs = 0L
    fun everyMinute(homeShowing: Boolean) {
        minute = System.currentTimeMillis()
        if (homeShowing) ThemeClock.tick(this)
        val min = mode.toIntOrNull() ?: if (mode == "day") 1440 else 0
        if (mode == "tod") { if (homeShowing) applyPart(); return }
        if (min == 0 || !homeShowing || !photo) return
        homeVisibleMs += 60_000
        if (homeVisibleMs >= min * 60_000L) { homeVisibleMs = 0; rotate() }
    }
    val rotationPool get() = walls.filter { it.id !in hide && (it.id in fav || if (it.online) it.source.isEmpty() || it.source in source.split(",") else "builtin" in source.split(",")) }
    fun rotate() {
        val pool = rotationPool
        if (pool.size < 2) return
        val i = pool.indexOfFirst { it.id == wall }
        wall = pool[(i + 1) % pool.size].id; phone?.setWallpaper(wall); save()
    }

    // ---------- By time of day (partNow/partWall/applyPart in main.js) ----------
    fun partNow(): String { val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY); return PARTS.lastOrNull { h >= it.third }?.first ?: "night" }
    /** The part's own photo, else one from the rotation: dark in the evening and at night, brighter by day, a different one each day. */
    fun partWall(part: String): String {
        wallFor[part]?.takeIf { id -> walls.any { it.id == id } }?.let { return it }
        val pool = rotationPool; val dark = part == "evening" || part == "night"
        val pick = pool.filter { it.light != dark }.ifEmpty { pool }
        val day = ((System.currentTimeMillis() + java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis())) / 86_400_000L).toInt()
        return if (pick.isEmpty()) "" else pick[(day + PARTS.indexOfFirst { it.first == part }) % pick.size].id
    }
    fun applyPart() {
        if (mode != "tod" || !photo || stack.size > 1) return
        val id = partWall(partNow()); if (id.isNotEmpty() && id != wall) { wall = id; phone?.setWallpaper(id); save() }
    }

    // ---------- Phone companion ----------
    private var companionLast = ""
    fun publishCompanion() {
        val p = phone ?: return
        val groups = JSONArray()
        listOf("Wallpaper" to listOf("bg", "wall", "mode", "motion", "ncalm"), "Home screen" to listOf("layout", "apps", "controls", "cwatch", "crecent"),
            "App icons" to listOf("istyle", "isize"), "Style" to listOf("focus", "material", "tint", "dglass"), "Text" to listOf("font", "tweight", "tsize"),
            "Inputs" to listOf("inputs", "iask"), "Clock" to listOf("cformat", "csec", "cdate", "csize", "cweight", "cpos", "ccal", "cwidget"),
            "Weather" to listOf("cweather", "wunit", "wicon", "wfx"), "Music" to listOf("cplaying", "cwave", "cart", "npdim", "clook", "plyric", "pword", "pbeat", "pqueue", "ptrans"),
            "News" to listOf("cnews", "nsrc"), "Add-ons" to listOf("aha", "aad"), "Performance" to listOf("perf"),
            "Night" to listOf("night", "nhours", "ndim", "idle"), "Screensaver" to listOf("saver", "svsrc", "svtime", "svlay", "svmotion", "svclock", "svpos", "svdate", "svmusic", "svphoto"),
        ).forEach { (name, axes) ->
            val items = JSONArray()
            axes.forEach { axis ->
                items.put(when {
                    axis == "wall" -> JSONObject().put("id", "wall").put("name", T("Wallpaper")).put("kind", "wall").put("value", wall)
                        .put("options", JSONArray(walls.map { JSONObject().put("value", it.id).put("label", T(it.name)).put("mine", it.source == "phone") }))
                    axis == "mode" -> JSONObject().put("id", "mode").put("name", T("Rotation")).put("kind", "list").put("value", mode)
                        .put("options", JSONArray(MODES.map { JSONObject().put("value", it.first).put("label", T(it.second)) }))
                    axis == "layout" -> JSONObject().put("id", "layout").put("name", T("Layout")).put("kind", "choice").put("value", if (shelf) "shelf" else v("layout"))
                        .put("options", JSONArray(listOf("list", "dock", "shelf").map { JSONObject().put("value", it).put("label", T(Axes.VALUE_NAMES.getValue(it))) }))
                    axis in Axes.TOGGLES -> JSONObject().put("id", axis).put("name", T(Axes.NAMES[axis] ?: axis)).put("kind", "toggle").put("value", v(axis))
                    else -> JSONObject().put("id", axis).put("name", T(Axes.NAMES[axis] ?: axis)).put("kind", if (axis == "nsrc") "list" else "choice").put("value", v(axis))
                        .put("options", JSONArray((if (axis == "font") fonts else Axes.VALUES[axis] ?: emptyList()).map { JSONObject().put("value", it).put("label", T(Axes.valueName(axis, it))) }))
                })
            }
            groups.put(JSONObject().put("name", T(name)).put("items", items))
        }
        val model = JSONObject().put("version", 1).put("lang", T.lang).put("saver", stack.any { it is SaverScreen }).put("cap", CAP)
            .put("groups", groups)
            .put("home", JSONArray(home.mapNotNull { app(it) }.map { JSONObject().put("id", it.id).put("name", nameOf(it)) }))
            .put("others", JSONArray(installed.filter { it.id !in home && folderOf(it.id) == null }.take(80).map { JSONObject().put("id", it.id).put("name", it.name) }))
            .put("backup", JSONObject().put("shore", "backup").put("format", 1).put("settings", serialise()))
            .put("inputs", JSONArray(inputs.map { JSONObject().put("id", it.id).put("name", nameOf(it)).put("cec", it.name) }))
            .put("labels", JSONObject().put("start", T("Start the screensaver now")).put("inputs", T("Inputs")).put("apps", T("Apps on Home"))
                .put("more", T("Other installed apps")).put("full", T("Home holds nine apps. Remove one first.")))
        val text = model.toString()
        if (text != companionLast) { companionLast = text; p.setState(text) }
    }

    /** A setting chosen on the phone (Companion.Commands.set). Home membership arrives as "home" with a JSON list. */
    fun companionSet(axis: String, value: String) {
        when (axis) {
            "home" -> runCatching { JSONArray(value) }.getOrNull()?.let { a -> strs(a, CAP).filter { app(it) != null }.takeIf { it.isNotEmpty() }?.let { homeMove(it) } }
            "saver" -> if (value == "start") push(SaverScreen()) else set(axis, value)
            "source" -> { source = value; online?.select(value, false); save() }
            else -> if (axis.startsWith("name:")) { nameFor = nameFor + (axis.removePrefix("name:") to value.take(40)); save() } else set(axis, value)
        }
    }

    fun restore(json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        if (o.optString("shore") != "backup") return
        val st = o.optJSONObject("settings") ?: return
        clean(st); source = st.optString("source", source); online?.select(source, false); save()
        note = "Settings restored"
    }
}
