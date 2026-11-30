package app.cleanframe.tv

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Info cards for Console and Stage: the date always, then weather, music, what you were watching, the next event,
 * a headline and the apps you opened lately, each only when there is something to show. Cards that don't fit are left out.
 */
@Composable
fun InfoCards(s: Shore, x: Float, y: Float, max: Float) {
    s.minute
    val c = LocalContext.current; val light = s.v("bg") == "light"
    val fg = if (light) Color(0xFF15171A) else Color.White; val sub = fg.copy(alpha = .64f)
    val bg = if (light) Color(0xB8FFFFFF) else Color(0x47000000); val edge = fg.copy(alpha = .1f)
    val now = Date()
    val cards = mutableListOf<Pair<Float, @Composable () -> Unit>>()
    cards += 300f to {
        Column {
            Txt(SimpleDateFormat("EEEE", Locale.getDefault()).format(now).replaceFirstChar { it.titlecase() }, 34f, fg, 600, s.homeFamily(), translate = false)
            Txt(DateFormat.getDateInstance(DateFormat.LONG, Locale.getDefault()).format(now).replace(Regex(",? \\d{4}$"), ""), 24f, sub, 500, translate = false)
        }
    }
    Info.weatherText(s)?.let { w ->
        val temp = w.substringBefore("  "); val label = w.substringAfter("  ", "")
        cards += 300f to { Column { Txt(temp, 40f, fg, 600, s.homeFamily(), translate = false); Txt(label, 24f, sub, 500, translate = false) } }
    }
    if (Info.playing(s)) {
        val p = Info.playing; val art = p.optString("art").removePrefix("/nowplaying/")
        cards += 460f to {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val cover = rememberBitmap("np:$art") { if (art.isEmpty()) null else Bitmaps.nowPlaying(c, art) }
                Box(Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)).background(fg.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                    if (cover != null) Image(cover, null, Modifier.size(84.dp), contentScale = ContentScale.Crop) else Icon("music", fg, 40.dp, 1.8f)
                }
                Box(Modifier.width(18.dp))
                Column { Txt(p.optString("title"), 26f, fg, 600, translate = false); Txt(p.optString("artist"), 22f, sub, 500, translate = false) }
            }
        }
    }
    Info.watch.firstOrNull { w -> !s.kids || s.installed.any { it.pkg == w.pkg && it.id in s.kidsApps } }?.let { w ->
        cards += 440f to {
            Column(Modifier.fillMaxWidth()) {
                Txt("Continue watching", 20f, sub, 500); Txt(w.title, 26f, fg, 600, translate = false)
                if (w.progress > 0f) { Box(Modifier.height(10.dp)); Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(fg.copy(alpha = .18f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(w.progress).background(fg)) } }
            }
        }
    }
    if (s.on("ccal") && Info.calendar.isNotEmpty()) cards += 420f to { Column { Txt("Next", 20f, sub, 500); Txt(Info.calendar, 26f, fg, 600, translate = false) } }
    if (s.on("cnews") && Info.news.isNotEmpty()) cards += 560f to { Column { Txt("Headline", 20f, sub, 500); Txt(Info.news, 24f, fg, 500, maxLines = 2, lineHeight = 30f, translate = false) } }
    val recent = s.used.filter { (it != s.lastApp || s.used.size == 1) && Kids.allowed(s, it) }.mapNotNull { s.app(it) }.take(4)
    if (recent.isNotEmpty()) cards += (48f + recent.size * 80f - 12f).coerceAtLeast(240f) to {
        Column {
            Txt("Opened lately", 20f, sub, 500); Box(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                recent.forEach { a -> Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(tileColor(a)), contentAlignment = Alignment.Center) { AppMark(s, a, 40.dp, 26.dp, Color.White) } }
            }
        }
    }
    var used = 0f
    val shown = cards.takeWhile { (w, _) -> (used + w <= max).also { if (it) used += w + 20f } }
    Row(Modifier.at(x, y), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        shown.forEach { (w, content) ->
            Box(Modifier.width(w.dp).height(132.dp).clip(RoundedCornerShape(24.dp)).background(bg).border(1.dp, edge, RoundedCornerShape(24.dp))
                .padding(horizontal = 24.dp), contentAlignment = Alignment.CenterStart) { content() }
        }
    }
}

/** Weather effects (wfx): rain, snow, fog or a storm over the photo, from the current weather. Full performance tier only. */
@androidx.compose.runtime.Composable
fun WeatherFx(s: Shore) {
    val w = Info.weather ?: return
    if (!s.on("wfx") || !s.on("cweather") || !s.photo || s.calm || System.currentTimeMillis() - w.optLong("at") > 3 * 3600_000L) return
    val code = w.optInt("code")
    // Holidays (20 Dec – 2 Jan): light snow when the sky itself brings nothing.
    val day = java.util.Calendar.getInstance().let { it.get(java.util.Calendar.MONTH) * 100 + it.get(java.util.Calendar.DAY_OF_MONTH) }
    val kind = when (code) { 45, 48 -> "fog"; in 51..67, in 80..82 -> "rain"; in 71..77, 85, 86 -> "snow"; in 95..99 -> "storm"; else -> if (day >= 1120 || day <= 2) "snow" else return }
    val heavy = code in listOf(65, 67, 75, 82, 86) || kind == "storm"
    var t by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(kind) {
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { t = (it - start) / 1e9f }
    }
    // Fixed pseudo-random drops: x, phase, speed, size, all 0..1.
    val drops = androidx.compose.runtime.remember(kind, heavy) {
        val r = java.util.Random(7); List(if (kind == "snow") (if (heavy) 140 else 80) else if (heavy) 220 else 120) { FloatArray(4) { r.nextFloat() } }
    }
    androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize()) {
        val W = size.width; val H = size.height
        when (kind) {
            "fog" -> for (i in 0..2) {
                val cx = ((t * (14f + i * 6f) + i * 700f) % (W + 1400f)) - 700f
                drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0x30FFFFFF), Color.Transparent), androidx.compose.ui.geometry.Offset(cx, H * (.55f + i * .15f)), 900f),
                    900f, androidx.compose.ui.geometry.Offset(cx, H * (.55f + i * .15f)))
            }
            "snow" -> drops.forEach { d ->
                val y = ((d[1] + t * (.04f + d[2] * .06f)) % 1f) * (H + 40f) - 20f
                val x = (d[0] * W + kotlin.math.sin(t * (.6f + d[2]) + d[1] * 6.28f) * 30f)
                drawCircle(Color.White.copy(alpha = .35f + d[3] * .45f), 2.5f + d[3] * 4f, androidx.compose.ui.geometry.Offset(x, y))
            }
            else -> {
                drops.forEach { d ->
                    val y = ((d[1] + t * (.7f + d[2] * .5f)) % 1f) * (H + 120f) - 60f; val x = d[0] * W - y * .08f
                    drawLine(Color.White.copy(alpha = .12f + d[3] * .22f), androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Offset(x - 5f, y + 34f + d[3] * 30f), 1.6f)
                }
                if (kind == "storm") { val p = t % 9f; if (p < .35f) drawRect(Color.White.copy(alpha = (if (p < .08f || p in .18f..0.26f) .22f else 0f))) }
            }
        }
    }
}
