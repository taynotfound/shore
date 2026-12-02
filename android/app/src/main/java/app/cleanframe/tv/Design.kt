package app.cleanframe.tv

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The web interface was drawn on a fixed 1920×1080 stage. The native one keeps those numbers:
 * inside [Stage], 1.dp is one stage pixel and 1.sp one CSS pixel of type, at any screen size.
 */
@Composable
fun Stage(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier) {
        val px = constraints.maxWidth / 1920f
        CompositionLocalProvider(LocalDensity provides Density(px, 1f)) { content() }
    }
}

/** Colours from style.css (.stage, .bg-dark, .bg-light). */
class Ink(val light: Boolean) {
    val ink = if (light) Color(0xFF1D1A16) else Color(0xFFF6F1E7)
    val mute = if (light) Color(0xB31D1A16) else Color(0xC2F6F1E7)
    val faint = if (light) Color(0x851D1A16) else Color(0x94F6F1E7)
    val line = if (light) Color(0x241D1A16) else Color(0x2EF6F1E7)
    val solid = if (light) Color(0xFF1D1A16) else Color(0xFFF3F3EF)
    val solidInk = if (light) Color(0xFFF2EFE8) else Color(0xFF141618)
    val solidMute = if (light) Color(0xB8F2EFE8) else Color(0xAD1D1A16)
    val warn = if (light) Color(0xFF8A4B00) else Color(0xFFFFD9A8)
    val ground = if (light) Color(0xFFF2EFE8) else Color(0xFF0D0D0D)
    val plate = if (light) Color(0x121D1A16) else Color(0x14F6F1E7)
    val lift = if (light) Color(0x211D1A16) else Color(0x26F6F1E7)
    companion object { val Dark = Ink(false); val Light = Ink(true) }
}

/** Manrope from assets-android (static weights, the variable file as fallback); the optional faces are variable TTFs from app/assets/fonts. */
object Fonts {
    private val files = mapOf(
        "manrope" to "fonts/Manrope.ttf", "geist" to "assets/fonts/geist/Geist-Variable.ttf",
        "newsreader" to "assets/fonts/newsreader/Newsreader-Variable.ttf", "inter" to "assets/fonts/inter/Inter-Variable.ttf",
        "outfit" to "assets/fonts/outfit/Outfit-Variable.ttf", "spacegrotesk" to "assets/fonts/spacegrotesk/SpaceGrotesk-Variable.ttf",
        "sora" to "assets/fonts/sora/Sora-Variable.ttf", "playfair" to "assets/fonts/playfair/PlayfairDisplay-Variable.ttf")
    val names = linkedMapOf("manrope" to "Manrope", "geist" to "Geist", "newsreader" to "Newsreader", "inter" to "Inter",
        "outfit" to "Outfit", "spacegrotesk" to "Space Grotesk", "sora" to "Sora", "playfair" to "Playfair Display")
    /** Weights per role, as FONTS in main.js: display (app names), ui (controls), clock. */
    val roles = mapOf("manrope" to intArrayOf(600, 500, 500), "newsreader" to intArrayOf(400, 400, 400), "playfair" to intArrayOf(400, 400, 400))
    private val cache = HashMap<String, FontFamily>()

    fun available(c: Context): List<String> = names.keys.filter { id ->
        try { c.assets.open(files.getValue(id)).close(); true } catch (e: Exception) { false }
    }

    fun family(c: Context, id: String): FontFamily = cache.getOrPut(id) {
        val path = files[id] ?: files.getValue("manrope")
        // Manrope: one static file per weight (scripts/build-native-fonts.py). Variable-font weights did not reach the
        // screen on TVs (every weight drew as the file's default ExtraLight), so the default face never depends on them.
        if (id == "manrope") try {
            return@getOrPut FontFamily((200..800 step 100).map { w -> Font("fonts/manrope/Manrope-$w.ttf", c.assets, FontWeight(w)) })
        } catch (e: Exception) { }
        try {
            FontFamily((200..800 step 100).map { w ->
                Font(path, c.assets, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
            })
        } catch (e: Exception) { if (id == "manrope") FontFamily.SansSerif else family(c, "manrope") }
    }

    fun role(id: String, role: Int) = FontWeight((roles[id] ?: intArrayOf(300, 400, 300))[role])
}

/** Line icons from main.js SVG, on a 24-unit grid: paths, rounded rects and circles. */
object Icons {
    sealed class E { class P(val d: String) : E(); class R(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float) : E(); class C(val x: Float, val y: Float, val r: Float) : E() }
    private fun p(vararg d: String) = d.map { E.P(it) }
    val set: Map<String, List<E>> = mapOf(
        "apps" to listOf(E.R(4f, 4f, 6.5f, 6.5f, 1.6f), E.R(13.5f, 4f, 6.5f, 6.5f, 1.6f), E.R(4f, 13.5f, 6.5f, 6.5f, 1.6f), E.R(13.5f, 13.5f, 6.5f, 6.5f, 1.6f)),
        "settings" to p("m9 3-.6 2.4-2 1.2L4 6l-2 3.5L3.8 11v2L2 14.5 4 18l2.4-.6 2 1.2L9 21h6l.6-2.4 2-1.2 2.4.6 2-3.5-1.8-1.5v-2L22 9.5 20 6l-2.4.6-2-1.2L15 3Z") + E.C(12f, 12f, 3.2f),
        "art" to listOf(E.R(3.5f, 4.5f, 17f, 15f, 2f), E.C(9f, 9.8f, 1.5f), E.P("m4.5 17.5 4.5-4.5 3 3 2.5-2.5 5 5")),
        "house" to p("M3.5 11 12 4l8.5 7", "M5.5 9.5V20h13V9.5", "M10.2 15.6a2.6 2.6 0 1 1 3.6 0c-.5.5-.8 1-.8 1.6h-2c0-.6-.3-1.1-.8-1.6Z"),
        "home" to p("M4 11 12 4.5l8 6.5v8a1 1 0 0 1-1 1h-4.5v-6h-5v6H5a1 1 0 0 1-1-1Z"),
        "music" to p("M9 18V5.5l11-2V16") + E.C(6.5f, 18f, 2.5f) + E.C(17.5f, 16f, 2.5f),
        "search" to listOf(E.C(10.5f, 10.5f, 6f), E.P("m15 15 5.5 5.5")),
        "input" to p("M4.5 6.5h15a1.5 1.5 0 0 1 1.5 1.5v4l-3 4.5H6L3 12V8a1.5 1.5 0 0 1 1.5-1.5Z", "M7.5 10.5h9"),
        "camera" to listOf(E.R(3f, 6.5f, 13f, 11f, 2f), E.P("m16 10.5 5-3v9l-5-3")),
        "lyrics" to p("M4.5 6h11M4.5 10.5h11M4.5 15h6", "M15.5 19v-6.5l4-1") + E.C(14f, 19f, 1.6f),
        "open" to p("M14 4.5h5.5V10", "m19.5 4.5-8 8", "M17 13.5v4.5a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 5 18V9a1.5 1.5 0 0 1 1.5-1.5H11"),
        "back" to p("m14.5 6-6 6 6 6"), "more" to p("m9.5 6 6 6-6 6"), "check" to p("m5 12.5 4.5 4.5L19 7.5"),
        "up" to p("m6 14.5 6-6 6 6"), "down" to p("m6 9.5 6 6 6-6"), "left" to p("m14.5 6-6 6 6 6"), "right" to p("m9.5 6 6 6-6 6"),
        "plus" to p("M12 5v14M5 12h14"), "minus" to p("M5 12h14"), "delete" to p("M9 6.5h11v11H9L3.5 12Z", "m12 9.8 4.4 4.4M16.4 9.8 12 14.2"),
        "space" to p("M4 10v4h16v-4"), "play" to p("M8 5.5v13l10.5-6.5Z"), "pause" to p("M8.5 5.5v13M15.5 5.5v13"),
        "prev" to p("M6.5 5.5v13M18 5.5v13l-9-6.5Z"), "next" to p("M17.5 5.5v13M6 5.5v13l9-6.5Z"),
        "light" to p("M9.5 17.5h5M10.5 20.5h3M12 3.5a6 6 0 0 0-3.5 10.9V16h7v-1.6A6 6 0 0 0 12 3.5Z"),
        "thermo" to p("M10 14.5V5a2 2 0 1 1 4 0v9.5a4 4 0 1 1-4 0Z", "M12 9v8"),
        "lock" to listOf(E.R(5f, 10.5f, 14f, 10f, 2f), E.P("M8 10.5V7.5a4 4 0 0 1 8 0v3")),
        "tv" to p("M4.5 5.5h15a1.5 1.5 0 0 1 1.5 1.5v9a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 16V7a1.5 1.5 0 0 1 1.5-1.5Z", "M8.5 20.5h7"),
        "person" to p("M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8Z", "M4.5 20a7.5 7.5 0 0 1 15 0"),
        "power" to p("M12 3.5v8", "M7 6.2a7.5 7.5 0 1 0 10 0"),
        "shield" to listOf(E.P("M12 3.5 19 6v5.5c0 4.3-2.9 7.6-7 9-4.1-1.4-7-4.7-7-9V6Z"), E.P("m9 12 2.2 2.2L15.5 10")),
        "calendar" to listOf(E.R(4f, 5.5f, 16f, 14.5f, 2f), E.P("M4 10h16M8.5 3.5v4M15.5 3.5v4")),
        "w-thermo" to listOf(E.P("M10 14.5V5a2 2 0 1 1 4 0v9.5a4 4 0 1 1-4 0Z"), E.P("M12 9v8")),
        "w-bulb" to listOf(E.P("M9.5 17.5h5M10.5 20.5h3M12 3.5a6 6 0 0 0-3.5 10.9V16h7v-1.6A6 6 0 0 0 12 3.5Z")),
        "w-door" to listOf(E.P("M6 20.5v-16h9v16M4 20.5h16"), E.P("M15 5.5l3.5 1.5v13.5"), E.C(12.5f, 12.5f, .8f)),
        "gift" to listOf(E.R(4f, 11f, 16f, 9f, 1.5f), E.R(3f, 7.5f, 18f, 3.5f, 1f), E.P("M12 7.5V20"), E.P("M12 7.5C10.5 4 6.5 3.5 6.8 5.8 7 7.2 9.5 7.5 12 7.5Zm0 0c1.5-3.5 5.5-4 5.2-1.7C17 7.2 14.5 7.5 12 7.5Z")),
        // Weather, from main.js SVG (w-*), named as weather.js iconName().
        "w-sun" to listOf(E.C(12f, 12f, 4f), E.P("M12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4")),
        "w-moon" to listOf(E.P("M19.5 14.5A8 8 0 0 1 9.5 4.5a8 8 0 1 0 10 10Z")),
        "w-partly" to listOf(E.P("M8.5 3.5v1.2M3.6 8.4h1.2M5 5l.9.9M13 5l-.9.9"), E.P("M5.6 11.4a3.6 3.6 0 0 1 6.5-2.9"), E.P("M8 19.5h9.5a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-.6A3.8 3.8 0 0 0 8 19.5Z")),
        "w-partly-night" to listOf(E.P("M10.8 6.6A4.4 4.4 0 0 1 5.4 9.8a4.4 4.4 0 0 0 5.4-3.2Z"), E.P("M8 19.5h9.5a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-.6A3.8 3.8 0 0 0 8 19.5Z")),
        "w-cloud" to listOf(E.P("M7 18.5h10.5a4 4 0 0 0 .4-8 5.6 5.6 0 0 0-10.8-.6A4.3 4.3 0 0 0 7 18.5Z")),
        "w-fog" to listOf(E.P("M7 13.5h10.5a3.6 3.6 0 0 0 .3-7.2 5.2 5.2 0 0 0-10-.5A3.9 3.9 0 0 0 7 13.5Z"), E.P("M4 17h16M6.5 20.5h11")),
        "w-drizzle" to listOf(E.P("M7 14.5h10.5a3.6 3.6 0 0 0 .3-7.2 5.2 5.2 0 0 0-10-.5A3.9 3.9 0 0 0 7 14.5Z"), E.P("M8.5 18v.5M12 18v.5M15.5 18v.5M10.3 21v.5M13.8 21v.5")),
        "w-rain" to listOf(E.P("M7 14.5h10.5a3.6 3.6 0 0 0 .3-7.2 5.2 5.2 0 0 0-10-.5A3.9 3.9 0 0 0 7 14.5Z"), E.P("m9 17.5-1 3M13 17.5l-1 3M17 17.5l-1 3")),
        "w-snow" to listOf(E.P("M7 14.5h10.5a3.6 3.6 0 0 0 .3-7.2 5.2 5.2 0 0 0-10-.5A3.9 3.9 0 0 0 7 14.5Z"), E.P("M8.5 18.5h.01M12 20.5h.01M15.5 18.5h.01M10.2 21.8h.01M13.8 21.8h.01")),
        "w-storm" to listOf(E.P("M7 14.5h10.5a3.6 3.6 0 0 0 .3-7.2 5.2 5.2 0 0 0-10-.5A3.9 3.9 0 0 0 7 14.5Z"), E.P("m12.8 15.5-2.3 3.5h3l-2.2 3.5")))
    private val parsed = HashMap<String, Path>()
    fun path(d: String): Path = parsed.getOrPut(d) { PathParser().parsePathString(d).toPath() }
}

@Composable
fun Icon(name: String, color: Color, size: Dp = 32.dp, stroke: Float = 1.6f, modifier: Modifier = Modifier) {
    val parts = Icons.set[name] ?: return Box(modifier.size(size))
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        scale(k, k, Offset.Zero) {
            val st = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            for (e in parts) when (e) {
                is Icons.E.P -> drawPath(Icons.path(e.d), color, style = st)
                is Icons.E.R -> drawRoundRect(color, Offset(e.x, e.y), Size(e.w, e.h), CornerRadius(e.r), style = st)
                is Icons.E.C -> drawCircle(color, e.r, Offset(e.x, e.y), style = st)
            }
        }
    }
}

/** The web's single easing: cubic-bezier(.2,.7,.2,1). */
val ShoreEase = androidx.compose.animation.core.CubicBezierEasing(.2f, .7f, .2f, 1f)

@Composable
fun rememberFont(c: Context, id: String) = remember(id) { Fonts.family(c, id) }
