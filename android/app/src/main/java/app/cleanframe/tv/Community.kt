package app.cleanframe.tv

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Community themes: a list kept in the Shore repository (themes/index.json), added to by pull request or by the
 * issue form the Share code opens. A theme only names Look settings Shore already has, so a bad entry can't do
 * more than a theme made by hand; anything unknown is dropped. Fetched only while the Themes page is open.
 */
object Community {
    const val URL = "https://raw.githubusercontent.com/taynotfound/shore/main/themes/index.json"
    private const val ISSUE = "https://github.com/taynotfound/shore/issues/new"
    private val ID = Regex("^[a-z0-9][a-z0-9-]{0,39}$")
    private const val FRESH = 6 * 3600_000L
    /** The settings a theme may set: how Home looks, never what it does (performance, ad blocking, Home Assistant…). */
    val LOOK = listOf("bg", "layout", "lstyle", "focus", "material", "tint", "dglass", "font", "tweight", "tsize", "apps", "controls", "istyle",
        "isize", "cpos", "csize", "cweight", "cformat", "cdate", "cweather", "csec", "cwave", "motion")

    data class Theme(val id: String, val name: String, val author: String, val note: String, val look: Map<String, String>, val wall: String)

    var list by mutableStateOf<List<Theme>>(emptyList())
    var state by mutableStateOf("idle") // idle, loading, ok, error
    @Volatile private var busy = false
    private var tried = 0L

    /** Keeps only settings Shore knows, with values it accepts. */
    fun clean(o: JSONObject?): Map<String, String> {
        o ?: return emptyMap()
        return o.keys().asSequence().mapNotNull { k ->
            val v = o.optString(k); val ok = Axes.VALUES[k] ?: if (k in Axes.TOGGLES) listOf("off", "on") else null
            if (k in LOOK && ok != null && v in ok) k to v else null
        }.toMap()
    }

    fun parse(js: String): List<Theme> {
        val a = JSONObject(js).optJSONArray("themes") ?: JSONArray()
        return (0 until minOf(a.length(), 200)).mapNotNull { n ->
            val o = a.optJSONObject(n) ?: return@mapNotNull null
            val id = o.optString("id"); val name = o.optString("name").trim()
            val look = clean(o.optJSONObject("look"))
            if (!ID.matches(id) || name.isEmpty() || look.isEmpty()) null
            else Theme(id, name.take(40), o.optString("author").trim().take(40), o.optString("description").trim().take(120), look,
                o.optString("wallpaper").takeIf { Regex("^[a-z0-9-]{1,40}$").matches(it) }.orEmpty())
        }.distinctBy { it.id }
    }

    fun load(s: Shore, force: Boolean = false) {
        val p = s.ctx.getSharedPreferences("community", android.content.Context.MODE_PRIVATE)
        if (list.isEmpty()) runCatching { list = parse(p.getString("index", "") ?: "") }
        val now = System.currentTimeMillis()
        if (busy || (!force && (now - tried < 60_000 || list.isNotEmpty() && now - p.getLong("at", 0) < FRESH))) { if (list.isNotEmpty() && state != "ok") state = "ok"; return }
        busy = true; tried = now; if (list.isEmpty()) state = "loading"
        // Debug builds may point at a local copy (adb: shared_prefs/community.xml, "url") to try a theme before its pull request.
        val url = if (BuildConfig.DEBUG) p.getString("url", null) ?: URL else URL
        Thread {
            val got = runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000; c.instanceFollowRedirects = false
                try {
                    if (c.responseCode != 200) error("HTTP ${c.responseCode}")
                    val text = c.inputStream.use { String(OnlineWallpapers.readAll(it, 256 * 1024), Charsets.UTF_8) }
                    text to parse(text)
                } finally { c.disconnect() }
            }.getOrNull()
            s.post {
                busy = false
                if (got != null) { list = got.second; state = "ok"; p.edit().putString("index", got.first).putLong("at", System.currentTimeMillis()).apply() }
                else state = if (list.isEmpty()) "error" else "ok"
            }
        }.start()
    }

    /** A theme from the phone: a community entry, or just its look. */
    fun fromPhone(s: Shore, json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull()
        val look = clean(o?.optJSONObject("look") ?: o)
        if (look.isEmpty()) { s.error = T("That theme has no Look settings Shore knows."); return }
        val wall = o?.optString("wallpaper").orEmpty()
        apply(s, Theme("phone", o?.optString("name").orEmpty(), "", "", look, wall))
        s.note = T("Theme from your phone applied")
    }

    fun applied(s: Shore, t: Theme) = t.look.all { (k, v) -> s.v(k) == v } && (t.wall.isEmpty() || s.wall == t.wall)

    fun apply(s: Shore, t: Theme) {
        s.look = s.look + t.look
        s.save(); if (t.wall.isNotEmpty() && s.walls.any { it.id == t.wall }) s.pickWall(t.wall)
    }

    /** This TV's Look as a community theme entry. */
    fun export(s: Shore): JSONObject {
        return JSONObject().put("id", "my-theme").put("name", "My theme").put("author", "").put("description", "")
            .put("look", JSONObject(LOOK.associateWith { s.v(it) })).put("wallpaper", if (s.photo) s.wall else "")
    }

    /** A link to the repository's issue form with this look filled in, for the Share code. */
    fun shareLink(s: Shore): String =
        ISSUE + "?labels=theme&title=" + java.net.URLEncoder.encode("Theme: My theme", "UTF-8") + "&body=" +
            java.net.URLEncoder.encode("Name, author and a line about it, then the look:\n\n```json\n" + export(s).toString() + "\n```\n", "UTF-8")

    fun qr(text: String): android.graphics.Bitmap {
        val hints = mapOf(com.google.zxing.EncodeHintType.MARGIN to 1, com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.L)
        val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0, hints)
        val px = IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
        return android.graphics.Bitmap.createBitmap(px, m.width, m.height, android.graphics.Bitmap.Config.ARGB_8888)
    }
}

/** A code for the phone with a few lines beside it: Share this look, Support Shore. OK or Back closes it. */
class QrScreen(val title: String, val crumb: String, val url: String, val body: String, val small: String) : Screen() {
    override fun key(s: Shore, k: String) { if (k == "back" || k == "ok") s.pop() }

    @Composable
    override fun Draw(s: Shore) = Sheet(s, title, crumb) {
        val ink = s.ink
        val code = remember(url) { runCatching { Community.qr(url).asImageBitmap() }.getOrNull() }
        Box(Modifier.at(140f, 244f).size(480.dp).background(Color.White, RoundedCornerShape(28.dp)).padding(24.dp)) {
            if (code != null) Image(code, null, Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
        }
        Column(Modifier.at(700f, 244f).width(1000.dp)) {
            Txt(body, 32f, ink.ink, 500, lineHeight = 46f, maxLines = 5)
            Box(Modifier.height(28.dp))
            Txt(small, 28f, ink.mute, 500, lineHeight = 40f, maxLines = 3)
        }
    }
}

fun shareLook(s: Shore) = s.push(QrScreen("Share this look", "Themes", Community.shareLink(s),
    "Point your phone’s camera at the code. It opens a form on GitHub with this TV’s look filled in: give it a name and send it, and it can become a community theme for everyone.",
    "Only the look is shared: layout, colours, text and the wallpaper’s name. Nothing about you or your apps."))

const val KOFI = "https://ko-fi.com/taygotkofi"
fun supportShore(s: Shore, crumb: String = "TV") = s.push(QrScreen("Support Shore", crumb, KOFI,
    "Shore is free and has no ads. If it makes your TV nicer, you can support it on Ko-fi: point your phone’s camera at the code.",
    "Thank you. Shore stays free either way, and asks only a few times."))
