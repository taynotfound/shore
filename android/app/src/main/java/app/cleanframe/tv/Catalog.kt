package app.cleanframe.tv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** A gallery photo: bundled (catalog.js) or downloaded by OnlineWallpapers (same shape). */
data class Wall(
    val id: String, val name: String, val src: String, val thumb: String, val tone: String,
    val frostVeil: Float, val online: Boolean, val source: String, val credit: String,
) {
    val light get() = tone == "light"
    val video get() = src.endsWith(".mp4")
    val gif get() = src.endsWith(".gif")
}

/** An app or input that can sit on Home. Brand apps keep their bundled mark. */
data class AppEntry(val id: String, val pkg: String, val name: String, val brand: String = "", val input: Boolean = false, val state: Int = 0, val folder: Boolean = false)

object Catalog {
    /** Brand id → Android TV package, from device-android.js. */
    val PACKAGES = linkedMapOf(
        "stremio" to "com.stremio.one", "netflix" to "com.netflix.ninja", "disneyplus" to "com.disney.disneyplus",
        "youtube" to "io.gh.reisxd.tizentube.cobalt", "appletv" to "com.apple.atve.androidtv.appletv",
        "primevideo" to "com.amazon.amazonvideo.livingroom", "applemusic" to "com.apple.android.music",
        "spotify" to "com.spotify.tv.android", "hbomax" to "com.wbd.stream", "tubi" to "com.tubitv",
        "joyn" to "de.prosiebensat1digital.seventv", "waipu" to "de.exaring.waipu", "twitch" to "tv.twitch.android.app",
        "ard" to "de.swr.avp.ard.tv", "zdf" to "com.zdf.android.mediathek", "arte" to "tv.arte.plus7")
    val FALLBACK = mapOf("youtube" to "com.google.android.youtube.tv")
    /** Legacy Tizen ids that older saved preferences use. */
    val TIZEN = mapOf("IkWsFHtOY9.Stremio" to "stremio", "org.tizen.netflix-app" to "netflix", "MCmYXNxgcu.DisneyPlus" to "disneyplus",
        "9Ur5IzDKqV.TizenYouTube" to "youtube", "com.samsung.tv.aria-video" to "appletv", "org.tizen.primevideo" to "primevideo",
        "org.tizen.apple.apple-music" to "applemusic", "rJeHak5zRg.Spotify" to "spotify", "5b8c3eb16b.BeamCTVDev" to "hbomax", "3KA0pm7a7V.TubiTV" to "tubi")
    val BRAND_NAMES = mapOf("stremio" to "Stremio", "netflix" to "Netflix", "disneyplus" to "Disney+", "youtube" to "YouTube",
        "appletv" to "Apple TV", "primevideo" to "Prime Video", "abciview" to "ABC iview", "sbs" to "SBS On Demand",
        "applemusic" to "Apple Music", "spotify" to "Spotify", "hbomax" to "HBO Max", "tubi" to "Tubi", "joyn" to "Joyn",
        "waipu" to "waipu.tv", "twitch" to "Twitch", "ard" to "ARD", "zdf" to "ZDF", "arte" to "ARTE")
    val PRIMARY = listOf("stremio", "netflix", "disneyplus", "youtube", "appletv", "primevideo", "abciview", "sbs", "applemusic")
    val ORDER = listOf("stremio", "netflix", "disneyplus", "youtube", "appletv", "primevideo", "applemusic")
    val MARKS = BRAND_NAMES.keys + listOf("hdmi", "console", "settop", "soundbar", "stick", "computer", "disc")
    val PKG_RE = Regex("^[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+$")

    fun brandOf(pkg: String) = PACKAGES.entries.firstOrNull { it.value == pkg || FALLBACK[it.key] == pkg }?.key ?: ""
    fun markAsset(brand: String) = "file:///android_asset/assets/icons/$brand.svg"

    // ---------- Wallpapers ----------
    private var bundled: List<Wall>? = null

    fun bundled(c: Context): List<Wall> = bundled ?: run {
        val js = c.assets.open("assets/wallpapers/catalog.js").bufferedReader().readText()
        parse(JSONArray(js.substring(js.indexOf('['), js.lastIndexOf(']') + 1)), false).also { bundled = it }
    }

    fun parse(a: JSONArray, online: Boolean): List<Wall> = (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        val id = o.optString("id"); if (id.isEmpty()) return@mapNotNull null
        Wall(id, o.optString("name", id), o.optString("src", "assets/wallpapers/$id.jpg"), o.optString("thumb", "assets/wallpapers/$id-thumb.jpg"),
            o.optString("tone", "light"), o.optDouble("frostVeil", .12).toFloat(), online || o.optBoolean("online"), o.optString("source"), o.optString("credit"))
    }

    /** A Coil model for an asset path: OnlineWallpapers' cache first, then the APK's assets. */
    fun image(c: Context, path: String): Any {
        val rel = path.removePrefix("assets/")
        val f = File(File(c.filesDir, "online"), rel)
        return if (f.exists()) f else "file:///android_asset/$path"
    }

    /** Pre-blurred whole-screen layers generated before packaging (docs/assets.md). */
    fun panel(w: Wall) = "assets/wallpapers/${w.id}-panel.jpg"
    fun material(w: Wall, m: String) = when (m) {
        "frost" -> "assets/materials/${w.id}-field-frost.jpg"
        "tint" -> "assets/materials/${w.id}-field-clear.jpg"
        else -> "assets/materials/${w.id}-study-soft.jpg"
    }
}

/** Interface text: English is the source; app/i18n/<lang>.js holds whole-string translations. */
object T {
    private var dict: JSONObject? = null
    val lang: String = Locale.getDefault().language

    private var rules: List<Pair<Regex, String>> = emptyList()

    fun load(c: Context) {
        if (lang == "en" || dict != null) return
        try { parse(c.assets.open("i18n/$lang.js").bufferedReader().readText()) } catch (e: Exception) { android.util.Log.w("Shore", "i18n $lang", e); dict = null; rules = emptyList() }
    }

    /** Reads CleanFrameI18n.load("xx", {dict}, [[/re/, 'repl'], ...]) without running the JavaScript. */
    fun parse(js: String) {
        val start = js.indexOf('{'); var i = start; var depth = 0; var q = 0.toChar()
        while (i < js.length) {
            val ch = js[i]
            if (q != 0.toChar()) { if (ch == '\\') i++ else if (ch == q) q = 0.toChar() }
            else if (ch == '"' || ch == '\'') q = ch
            else if (ch == '/' && js.startsWith("/*", i)) i = js.indexOf("*/", i) + 1
            else if (ch == '/' && js.startsWith("//", i)) i = js.indexOf('\n', i)
            else if (ch == '{') depth++
            else if (ch == '}' && --depth == 0) break
            i++
        }
        // org.json accepts single quotes and comments, not trailing commas.
        dict = JSONObject(js.substring(start, i + 1).replace(Regex(""",(\s*\})"""), "$1"))
        rules = Regex("""\[/((?:\\/|[^/])+)/([a-z]*),\s*'((?:\\'|[^'])*)'\]""").findAll(js.substring(i)).mapNotNull {
            runCatching { Regex(it.groupValues[1].replace("\\/", "/"), if ('i' in it.groupValues[2]) setOf(RegexOption.IGNORE_CASE) else emptySet()) to it.groupValues[3].replace("\\'", "'") }.getOrNull()
        }.toList()
    }

    operator fun invoke(s: String): String {
        val d = dict ?: return s
        if (s.isEmpty()) return s
        if (d.has(s)) return d.optString(s, s)
        for ((re, out) in rules) re.find(s)?.let { m -> return Regex("""\$(\d)""").replace(out) { invoke(m.groupValues.getOrElse(it.groupValues[1].toInt()) { "" }) } }
        // Summaries such as "Glass, Soft" translate part by part, as in i18n.js.
        return if (s.indexOf(", ") > 0) s.split(", ").joinToString(", ") { invoke(it) } else s
    }
}
