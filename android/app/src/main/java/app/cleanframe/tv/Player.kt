package app.cleanframe.tv

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * The music view, ported from addons/player.js: cover, progress you can seek, the five controls, synced
 * lyrics that light word by word (LRCLIB through Lyrics.java), their translation, Up next and the beat pulse.
 * Detail comes from the media session once a second; between polls the position runs on locally.
 */
class MusicScreen : Screen() {
    private val PB = listOf("prev", "toggle", "next", "lyrics", "app")
    var b by mutableIntStateOf(1)
    var zone by mutableStateOf("buttons")
    var d by mutableStateOf<JSONObject?>(null)
    var at by mutableLongStateOf(0L)
    var now by mutableLongStateOf(System.currentTimeMillis())
    var seekTo = -1L; var seekUntil = 0L
    /** Lines: (start ms, text, timed words or null). */
    var lines by mutableStateOf<List<Triple<Long, String, List<Pair<Long, String>>?>>>(emptyList())
    var lyState by mutableStateOf("")
    var plain by mutableStateOf("")
    var tr by mutableStateOf<List<String>?>(null)
    private var lyKey = ""
    var beat by mutableFloatStateOf(0f)

    private fun found() = d?.optBoolean("found") == true
    private fun pkg() = d?.optString("pkg")?.takeIf { it.isNotEmpty() } ?: Info.playing.optString("pkg")

    fun pos(): Long { val x = d ?: return 0; if (!found()) return 0
        if (seekTo >= 0 && now < seekUntil) return seekTo
        val dur = x.optLong("dur").takeIf { it > 0 } ?: Long.MAX_VALUE
        return minOf(dur, x.optLong("pos") + ((now - at) * x.optDouble("speed", 0.0)).toLong()) }

    private fun poll(s: Shore) {
        val r = runCatching { JSONObject(s.bridge.nowPlayingDetail(pkg(), s.on("clook"))) }.getOrNull() ?: return
        var ly: JSONObject? = null; var t: JSONObject? = null
        val key = r.optString("artist") + "\n" + r.optString("title")
        val fresh = key != lyKey
        if (r.optBoolean("found") && s.on("plyric") && (fresh || lyState == "pending" || lyState == ""))
            ly = runCatching { JSONObject(Lyrics.get(r.optString("artist"), r.optString("title"), r.optString("album"), (r.optLong("dur") / 1000).toInt())) }.getOrNull()
        val synced = ly?.optJSONArray("synced")
        if (s.on("ptrans") && (ly?.optString("state") ?: lyState) == "ok" && (tr == null || fresh)) {
            val texts = if (synced != null) (0 until synced.length()).map { synced.optJSONArray(it)?.optString(1) ?: "" } else lines.map { it.second }
            if (texts.isNotEmpty()) t = runCatching { JSONObject(Lyrics.translate(texts.joinToString("\n"), Locale.getDefault().language)) }.getOrNull()
        }
        s.post {
            if (r.optBoolean("found")) {
                if (seekTo >= 0 && System.currentTimeMillis() < seekUntil && kotlin.math.abs(r.optLong("pos") - seekTo) > 3000) r.put("pos", pos()) // the app hasn't reported the jump yet
                else seekTo = -1
                if (fresh) { lyKey = key; lines = emptyList(); lyState = ""; plain = ""; tr = null; Beat.reset() } // a new song: new lyrics, and the pulse learns its drums again
                ly?.let { j ->
                    lyState = j.optString("state").takeIf { it in setOf("pending", "ok", "none", "instrumental") } ?: "none"
                    plain = j.optString("plain")
                    val a = j.optJSONArray("synced") ?: JSONArray()
                    lines = (0 until a.length()).mapNotNull { n -> val l = a.optJSONArray(n) ?: return@mapNotNull null
                        val w = l.optJSONArray(2)?.let { ws -> (0 until ws.length()).mapNotNull { k -> ws.optJSONArray(k)?.let { it.optLong(0) to it.optString(1) } } }?.takeIf { it.isNotEmpty() }
                        Triple(l.optLong(0), l.optString(1), w) }
                }
                t?.let { j -> if (j.optString("state") == "ok") { val ls = j.optJSONArray("lines"); if (ls != null && ls.length() == lines.size) tr = (0 until ls.length()).map { ls.optString(it) } } }
            }
            d = r; at = System.currentTimeMillis()
        }
    }

    private fun seek(s: Shore, delta: Long) {
        val x = d ?: return; if (!found() || !x.optBoolean("seek")) return
        val dur = x.optLong("dur"); val to = (pos() + delta).coerceIn(0, if (dur > 0) dur - 1000 else Long.MAX_VALUE)
        if (!s.bridge.nowPlayingSeek(x.optString("pkg"), to.toDouble())) { s.note = "Couldn’t control the music."; return }
        seekTo = to; seekUntil = System.currentTimeMillis() + 2500; x.put("pos", to); at = System.currentTimeMillis()
    }

    private fun button(s: Shore, id: String) {
        val x = d ?: JSONObject()
        when (id) {
            "lyrics" -> { s.toggle("plyric"); lyKey = "" }
            "app" -> x.optString("pkg").takeIf { it.isNotEmpty() }?.let { s.bridge.launch(it) }
            else -> {
                if (!s.bridge.nowPlayingControl(pkg(), id)) { s.note = "Couldn’t control the music."; return }
                if (id == "toggle" && found()) { x.put("pos", pos()); at = System.currentTimeMillis(); val p = x.optBoolean("playing"); x.put("speed", if (p) 0 else 1); x.put("playing", !p); d = JSONObject(x.toString()) }
            }
        }
    }

    override fun key(s: Shore, k: String) {
        val seekable = found() && d?.optBoolean("seek") == true
        if (k == "back") { s.pop(); return }
        if (zone == "bar") { when { !seekable || k == "down" -> zone = "buttons"; k == "left" -> seek(s, -10_000); k == "right" -> seek(s, 10_000); k == "ok" -> button(s, "toggle") }; return }
        when (k) { "left" -> if (b > 0) b--; "right" -> if (b < PB.size - 1) b++; "up" -> if (seekable) zone = "bar"; "ok" -> button(s, PB[b]); "hold" -> button(s, "app") }
    }

    private fun time(ms: Long): String { val t = (ms / 1000).coerceAtLeast(0); val m = t / 60; val h = m / 60
        return (if (h > 0) "$h:" + String.format(Locale.US, "%02d", m % 60) else "$m") + ":" + String.format(Locale.US, "%02d", t % 60) }

    /** The lyric line playing now: the last synced line that has started. */
    private fun lineAt(p: Long): Int { var lo = 0; var hi = lines.size - 1; var a = -1
        while (lo <= hi) { val mid = (lo + hi) / 2; if (lines[mid].first <= p + 250) { a = mid; lo = mid + 1 } else hi = mid - 1 }; return a }

    /** How many words of the line are lit: timed words exactly, else spread by their length over the time the line is sung. */
    private fun lit(n: Int, p: Long): Int {
        val (t0, text, timed) = lines[n]
        if (timed != null) return timed.count { it.first <= p + 120 }
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }; val total = words.sumOf { it.length + 1 }.coerceAtLeast(1)
        val span = minOf((if (n + 1 < lines.size) lines[n + 1].first else t0 + 6000) - t0 - 150, maxOf(900L, total * 70L))
        val f = if (span > 0) (p + 250 - t0).toFloat() / span else 1f
        var done = 0; var l = 0
        words.forEachIndexed { i, w -> if (done.toFloat() / total <= f) l = i + 1; done += w.length + 1 }
        return l
    }

    @Composable override fun Draw(s: Shore) {
        val c = LocalContext.current
        LaunchedEffect(Unit) { while (true) { withContext(Dispatchers.IO) { poll(s) }; delay(1000) } }
        LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(100) } }
        val pulse = s.on("pbeat") && !s.calm
        DisposableEffect(pulse) {
            var on = pulse && Beat.start(c)
            val h = android.os.Handler(android.os.Looper.getMainLooper())
            val loop = object : Runnable { override fun run() { if (!on) return; val v = Beat.level().toFloat().coerceAtLeast(0f); beat = if (v > beat) v else beat * .7f; h.postDelayed(this, 33) } }
            if (on) h.post(loop)
            onDispose { on = false; h.removeCallbacks(loop); Beat.stop(); beat = 0f }
        }
        val x = d ?: Info.playing; val ok = found(); val playing = x.optBoolean("playing")
        val art = x.optString("art").removePrefix("/nowplaying/"); val back = x.optString("back").removePrefix("/nowplaying/")
        val cover = rememberBitmap("np:$art") { if (art.isEmpty()) null else Bitmaps.nowPlaying(c, art) }
        val wideArt = rememberBitmap("np:$back") { if (back.isEmpty()) null else Bitmaps.nowPlaying(c, back) }
        val ink = Ink.Dark
        val showLy = s.on("plyric") && (lyState == "ok" || lyState == "pending")
        val wide = animated(if (showLy) 1f else 0f, s, 420)
        val p = pos(); val dur = x.optLong("dur"); val frac = if (dur > 0) (p.toFloat() / dur).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxSize().background(Color(0xFF0D0F10))) {
            (wideArt ?: cover)?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { val k = 1.08f + beat * .04f; scaleX = k; scaleY = k; alpha = if (wideArt != null) 1f else .5f }, contentScale = ContentScale.Crop) }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xCC000000), .55f to Color(0x99000000), 1f to Color(0x66000000))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.6f to Color.Transparent, 1f to Color(0x99000000))))
            // Cover and info: side by side alone; stacked in a column when lyrics share the screen.
            val size = 520f - 200f * wide
            Box(Modifier.at(140f, 220f - 80f * wide).size(size.dp).graphicsLayer { val k = 1f + beat * .02f; scaleX = k; scaleY = k }.clip(RoundedCornerShape(28.dp)).background(ink.plate)) {
                cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon("music", ink.mute, 120.dp) }
            }
            val ix = 740f + (140f - 740f) * wide; val iy = 260f + (520f - 260f) * wide; val iw = 1040f - 380f * wide
            Column(Modifier.at(ix, iy).width(iw.dp)) {
                Txt(if (!ok) "" else if (playing) T("Playing on " + x.optString("app")) else T("Paused · " + x.optString("app")), 26f, ink.mute, 500, translate = false)
                Txt(if (ok) x.optString("title") else if (x.optBoolean("access", true)) T("Nothing is playing") else T("Allow Shore in Notification access"),
                    64f - 20f * wide, ink.ink, 500, s.homeFamily(), -1f, 76f - 22f * wide, maxLines = 2, translate = false, modifier = Modifier.padding(top = 12.dp))
                Txt(listOf(x.optString("artist"), x.optString("album")).filter { it.isNotEmpty() }.joinToString(" · "), 32f - 4f * wide, ink.mute, 500, translate = false, modifier = Modifier.padding(top = 8.dp))
                // The bar: focus it (Up) to jump 10 seconds.
                val barW = iw.coerceAtMost(900f); val bf = animated(if (zone == "bar") 1f else 0f, s, 140)
                Box(Modifier.padding(top = 36.dp).width(barW.dp).height(28.dp), contentAlignment = Alignment.CenterStart) {
                    Box(Modifier.width(barW.dp).height((6 + 4 * bf).dp).clip(RoundedCornerShape(5.dp)).background(ink.line)) {
                        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = frac; transformOrigin = TransformOrigin(0f, .5f) }.background(ink.ink)) }
                    if (dur > 0) Box(Modifier.at(frac * barW - 10f * (1 + bf), 0f).size((20 * (1 + bf)).dp).graphicsLayer { alpha = .4f + .6f * bf }.background(Color.White, CircleShape))
                }
                Row(Modifier.width(barW.dp).padding(top = 6.dp)) {
                    Txt(if (ok && dur > 0) time(p) else "", 24f, ink.mute, 500, translate = false); Box(Modifier.weight(1f))
                    Txt(if (ok && dur > 0) "−" + time(dur - p) else "", 24f, ink.mute, 500, translate = false) }
                Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    PB.forEachIndexed { n, id ->
                        val focus = zone == "buttons" && n == b; val big = id == "toggle"; val on = id == "lyrics" && s.on("plyric")
                        val f = animated(if (focus) 1f else 0f, s, 140); val sz = if (big) 112f else 88f
                        Box(Modifier.size(sz.dp).graphicsLayer { val k = 1f + .06f * f; scaleX = k; scaleY = k }.background(if (focus) ink.solid else if (on) ink.lift else ink.plate, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(when (id) { "toggle" -> if (playing) "pause" else "play"; "app" -> "open"; else -> id }, if (focus) ink.solidInk else ink.ink, (if (big) 48 else 36).dp, 2f)
                        }
                    }
                }
                val next = x.optJSONArray("next")
                if (s.on("pqueue") && ok && next != null && next.length() > 0 && wide < .5f) Column(Modifier.padding(top = 40.dp).graphicsLayer { alpha = 1f - 2 * wide }) {
                    Txt("Up next", 26f, ink.mute, 600)
                    (0 until minOf(3, next.length())).forEach { n -> next.optJSONObject(n)?.let { q ->
                        Txt(q.optString("title") + q.optString("artist").let { if (it.isEmpty()) "" else " · $it" }, 28f, ink.ink, 500, translate = false, modifier = Modifier.padding(top = 8.dp)) } }
                }
            }
            if (wide > 0f) Box(Modifier.at(900f, 0f).size(900.dp, 1080.dp).graphicsLayer { alpha = wide }) { LyricLines(s, p) }
            val hint = if (zone == "bar") "Left and right jump 10 seconds" else when (PB[b]) {
                "toggle" -> if (playing) "Pause" else "Play"; "prev" -> "Previous"; "next" -> "Next"; "lyrics" -> if (s.on("plyric")) "Hide lyrics" else "Show lyrics"
                else -> T("Open") + " " + x.optString("app").ifEmpty { T("app") } }
            Box(Modifier.at(140f, 984f)) { Txt(hint, 26f, ink.mute, 500) }
            val credit = when { lyState == "ok" && s.on("plyric") -> if (tr != null) "Lyrics from LRCLIB, translated by Google" else "Lyrics from LRCLIB"
                lyState == "instrumental" && s.on("plyric") -> "Instrumental"; lyState == "none" && s.on("plyric") && ok -> "No lyrics for this song"; else -> "" }
            if (credit.isNotEmpty()) Box(Modifier.at(1100f, 984f).width(700.dp), contentAlignment = Alignment.CenterEnd) { Txt(credit, 24f, ink.faint, 500) }
            s.note?.let { Box(Modifier.at(140f, 940f)) { Txt(it, 26f, ink.warn) } }
        }
    }

    /** Synced lines ripple up, the line playing now at full size and its words lit in turn; plain lyrics scroll with the song. */
    @Composable private fun LyricLines(s: Shore, p: Long) {
        val ink = Ink.Dark
        if (lyState == "pending") { Box(Modifier.at(0f, 480f)) { Txt("Looking for lyrics…", 36f, ink.mute, 500) }; return }
        if (lines.isEmpty()) {
            val dur = d?.optLong("dur") ?: 0; val frac = if (dur > 0) (p.toFloat() / dur).coerceIn(0f, 1f) else 0f
            val shift = animated(frac * 1400f, s, 800)
            Box(Modifier.size(900.dp, 1080.dp).fadeEdges(true, true, 160.dp, false, 0f)) {
                Txt(plain, 36f, ink.ink, 500, lineHeight = 54f, maxLines = 200, translate = false, modifier = Modifier.padding(top = 200.dp).width(860.dp).graphicsLayer { translationY = -shift }) }
            return
        }
        val a = lineAt(p); val word = s.on("pword")
        val heights = lines.mapIndexed { n, l -> (if (l.second.isEmpty()) 72f else 60f * (1 + l.second.length / 30).coerceAtMost(3)) + (if (tr?.getOrNull(n)?.let { it.isNotEmpty() && it != l.second } == true) 44f else 0f) + 28f }
        val tops = heights.runningFold(0f) { acc, h -> acc + h }
        val target = if (a > 0) tops[a] else 0f
        Box(Modifier.size(900.dp, 1080.dp).clip(RoundedCornerShape(0.dp)).fadeEdges(true, true, 220.dp, false, 0f)) {
            lines.forEachIndexed { n, (_, text, timed) ->
                val dd = n - a
                if (dd < -4 || dd > 12) return@forEachIndexed
                val y = animated(380f + tops[n] - target, s, 520 + (if (dd > 0) minOf(dd, 7) * 55 else 0))
                val k = animated(if (n == a) 1f else .94f, s, 400)
                val col = if (n == a) ink.ink else if (n < a) ink.ink.copy(alpha = .38f) else ink.ink.copy(alpha = .5f)
                Column(Modifier.at(0f, y).width(860.dp).graphicsLayer { scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) }) {
                    if (text.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 16.dp)) { repeat(3) { Box(Modifier.size(16.dp).background(col, CircleShape)) } }
                    else if (n == a && word) {
                        val words = timed?.map { it.second } ?: text.split(Regex("\\s+")).filter { it.isNotEmpty() }; val l = lit(n, p)
                        Text(buildAnnotatedString { words.forEachIndexed { i, w -> withStyle(SpanStyle(color = if (i < l) ink.ink else ink.ink.copy(alpha = .45f))) { append(w) }; if (i < words.size - 1) append(" ") } },
                            fontSize = 52.sp, lineHeight = 60.sp, fontWeight = FontWeight.SemiBold, fontFamily = s.homeFamily(), letterSpacing = (-.5).sp)
                    } else Text(text, color = col, fontSize = 52.sp, lineHeight = 60.sp, fontWeight = FontWeight.SemiBold, fontFamily = s.homeFamily(), letterSpacing = (-.5).sp)
                    tr?.getOrNull(n)?.takeIf { it.isNotEmpty() && it != text }?.let { Txt(it, 30f, ink.mute, 500, translate = false, maxLines = 2, modifier = Modifier.padding(top = 4.dp)) }
                }
            }
        }
    }
}
