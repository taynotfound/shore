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

    fun pool(s: Shore): List<Wall> {
        val all = s.walls.filter { it.id !in s.hide && !it.video }
        val p = when (s.v("svsrc")) { "builtin" -> all.filter { !it.online }; "every" -> all; else -> all.filter { it.id in s.fav || !it.online || it.source in s.source.split(",") } }
        return p.ifEmpty { listOf(s.wallOf()) }
    }

    override fun key(s: Shore, k: String) { s.pop() }

    @Composable override fun Draw(s: Shore) {
        val p = pool(s); val secs = (s.v("svtime").toIntOrNull() ?: 30).toLong()
        LaunchedEffect(p.size) { while (true) { delay(secs * 1000); n = (n + 1) % p.size } }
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
            if (s.on("svclock")) {
                val (time, ampm) = clockText(s)
                val moving = s.v("svpos") == "move"
                val slot = ((s.minute / 60000) % 4).toInt()
                val x = if (moving) listOf(140f, 1100f, 140f, 1100f)[slot] else 140f
                val y = if (moving) listOf(720f, 720f, 120f, 120f)[slot] else 760f
                Column(Modifier.at(x, y)) {
                    Txt(time + if (ampm.isEmpty()) "" else " $ampm", 120f, Color.White, 300, s.homeFamily(), -3f, 140f, shadow = true, translate = false)
                    if (s.on("svdate")) Info.lines(s).firstOrNull()?.let { Txt(it, 32f, Color(0xE0FFFFFF), 500, shadow = true, translate = false) }
                    if (s.on("svmusic") && Info.playing(s)) Txt(Info.playing.optString("title") + " · " + Info.playing.optString("artist"), 28f, Color(0xC0FFFFFF), 500, shadow = true, translate = false)
                }
            }
            if (s.on("svphoto")) Box(Modifier.fillMaxSize().padding(end = 80.dp, bottom = 64.dp), contentAlignment = Alignment.BottomEnd) {
                Txt(listOf(w.name, w.credit).filter { it.isNotEmpty() }.joinToString(" · "), 24f, Color(0xC0FFFFFF), 500, shadow = true, translate = false)
            }
        }
    }
}
