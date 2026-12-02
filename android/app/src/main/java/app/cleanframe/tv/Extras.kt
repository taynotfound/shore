package app.cleanframe.tv

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONObject

// ---------------------------------------------------------------- Screensaver

/** Photos one after another, the clock drifting so nothing burns in. Any key wakes Home. */
class SaverScreen : Screen() {
    override val sheet = false
    var n by mutableIntStateOf(0)
    var step by mutableIntStateOf(0)   // photos shown; the clock moves on every fourth (SAVER_MOVE_EVERY)

    fun pool(s: Shore): List<Wall> {
        val all = s.walls.filter { it.id !in s.hide && !it.video }
        val p = when (s.v("svsrc")) { "builtin" -> all.filter { !it.online }; "every" -> all; else -> all.filter { it.id in s.fav || !it.online || it.source in s.source.split(",") } }
        return p.ifEmpty { listOf(s.wallOf()) }
    }

    override fun key(s: Shore, k: String) { s.pop() }

    @Composable override fun Draw(s: Shore) {
        val p = pool(s); val secs = (s.v("svtime").toIntOrNull() ?: 30).toLong()
        LaunchedEffect(p.size) { while (true) { delay(secs * 1000); n = (n + 1) % p.size; step++ } }
        val w = p[n % p.size]
        val drift = s.v("svmotion") == "drift" && !s.calm
        val t = if (drift) rememberInfiniteTransition(label = "drift").animateFloat(0f, 1f, infiniteRepeatable(tween((secs * 1000).toInt(), easing = LinearEasing), RepeatMode.Reverse), label = "d").value else 0f
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            androidx.compose.animation.Crossfade(targetState = w, animationSpec = tween(1200), label = "saver") { wall ->
                Box(Modifier.fillMaxSize().graphicsLayer { val sc = 1.06f + .04f * t; scaleX = sc; scaleY = sc; translationX = (t - .5f) * 40f }) {
                    Photo(Catalog.image(s.ctx, wall.src), fade = 0)
                }
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.6f to Color.Transparent, 1f to Color(0x80000000))))
            // As .sv-info in style.css: a corner (bottom left, bottom right, top right, top left), the clock at 168 px,
            // the date with the weather icon, what's playing with its cover, and the headline.
            val corner = if (s.v("svpos") == "move") (step / 4) % 4 else 0
            val right = corner == 1 || corner == 2; val top = corner >= 2
            Box(Modifier.fillMaxSize().padding(start = 120.dp, end = 120.dp, top = 96.dp, bottom = 104.dp),
                contentAlignment = when (corner) { 1 -> Alignment.BottomEnd; 2 -> Alignment.TopEnd; 3 -> Alignment.TopStart; else -> Alignment.BottomStart }) {
                androidx.compose.animation.Crossfade(targetState = corner, animationSpec = tween(900), label = "corner") { _ ->
                Column(Modifier.widthIn(max = 1100.dp), horizontalAlignment = if (right) Alignment.End else Alignment.Start) {
                    val align = if (right) androidx.compose.ui.text.style.TextAlign.End else null
                    if (s.on("svclock")) {
                        val (time, ampm) = clockText(s)
                        Txt(time + if (ampm.isEmpty()) "" else " $ampm", 168f, Color.White, 300, s.homeFamily(), -4f, 176f, shadow = true, translate = false)
                    }
                    if (s.on("svdate")) {
                        val d = Info.dateText(); val w = if (s.on("cweather")) Info.weatherText(s).orEmpty() else ""
                        val icon = if (w.isNotEmpty() && s.on("wicon")) Info.weatherIcon() else ""
                        Row(Modifier.graphicsLayer { alpha = .88f }, verticalAlignment = Alignment.CenterVertically) {
                            Txt(d + if (w.isNotEmpty()) "  ·  " else "", 36f, Color.White, 500, s.homeFamily(), 0f, 48f, shadow = true, translate = false)
                            if (icon.isNotEmpty()) Icon("w-$icon", Color.White, 41.dp, 1.7f, Modifier.padding(end = 11.dp))
                            if (w.isNotEmpty()) Txt(w, 36f, Color.White, 500, s.homeFamily(), 0f, 48f, shadow = true, translate = false)
                        }
                    }
                    if (s.on("cplaying") && s.on("svmusic") && Info.playing(s)) {
                        val p = Info.playing; val art = p.optString("art").removePrefix("/nowplaying/")
                        val cover = rememberBitmap("np:$art") { if (art.isEmpty()) null else Bitmaps.nowPlaying(s.ctx, art) }
                        val artist = p.optString("artist"); val app = p.optString("app")
                        Row(Modifier.padding(top = 36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                            val coverBox: @Composable () -> Unit = { cover?.let { Image(it, null, Modifier.size(168.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop) } }
                            if (!right) coverBox()
                            Column(horizontalAlignment = if (right) Alignment.End else Alignment.Start) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (s.on("cwave")) LevelMeter(Color.White, !s.potato, Modifier.padding(end = 16.dp), 36f, 28f, 5f)
                                    Txt(p.optString("title"), 44f, Color.White, 600, s.homeFamily(), -.6f, 54f, Modifier.widthIn(max = 880.dp), shadow = true, translate = false)
                                }
                                if (artist.isNotEmpty() || app.isNotEmpty()) Txt(artist + (if (artist.isNotEmpty() && app.isNotEmpty()) " — " else "") + app, 30f, Color.White.copy(alpha = .82f), 500,
                                    s.homeFamily(), 0f, 40f, Modifier.widthIn(max = 880.dp), shadow = true, translate = false)
                            }
                            if (right) coverBox()
                        }
                    }
                    if (s.on("svdate") && s.on("cnews") && Info.news.isNotEmpty())
                        Txt(Info.news, 28f, Color.White.copy(alpha = .82f), 500, s.homeFamily(), 0f, 38f, Modifier.padding(top = 10.dp).widthIn(max = 900.dp), shadow = true, maxLines = 2, translate = false, align = align)
                }
                }
            }
            if (s.on("svphoto")) Box(Modifier.fillMaxSize().padding(end = 80.dp, bottom = 64.dp), contentAlignment = Alignment.BottomEnd) {
                Txt(listOf(w.name, w.credit).filter { it.isNotEmpty() }.joinToString(" · "), 24f, Color(0xC0FFFFFF), 500, shadow = true, translate = false)
            }
        }
    }
}
