package app.cleanframe.tv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.util.concurrent.Executors

/** Decoded images shared by every screen; decoding happens off the main thread. */
object Bitmaps {
    private val cache = object : android.util.LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    val pool = Executors.newFixedThreadPool(2)

    fun cached(key: String): ImageBitmap? = cache.get(key)

    fun asset(c: Context, path: String, sample: Int = 1): ImageBitmap? = cache.get("$path@$sample") ?: try {
        val model = Catalog.image(c, path)
        val o = BitmapFactory.Options().apply { inSampleSize = sample }
        val b = if (model is java.io.File) BitmapFactory.decodeFile(model.path, o) else c.assets.open(path).use { BitmapFactory.decodeStream(it, null, o) }
        b?.asImageBitmap()?.also { cache.put("$path@$sample", it) }
    } catch (e: Exception) { null }

    /** Installed app icons through AppIconHandler, so icon packs and the mono style match the web build. */
    fun appIcon(c: Context, path: String, banner: Boolean = false): ImageBitmap? = cache.get("icon:$banner:$path") ?: try {
        val r = AppIconHandler(c, banner).handle(path)
        r?.data?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()?.also { cache.put("icon:$banner:$path", it) }
    } catch (e: Exception) { null }

    fun watch(c: Context, id: String): ImageBitmap? = cache.get("wn:$id") ?: try {
        WatchNext.get(c).handler().handle("img/$id.jpg")?.data?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()?.also { cache.put("wn:$id", it) }
    } catch (e: Exception) { null }
    /** Top Shelf cards, heroes and soft banners ("/topshelf/…"), and Watch Next cards ("wn:<id>"). */
    fun rec(c: Context, s: Shore, path: String): ImageBitmap? = if (path.startsWith("wn:")) watch(c, path.removePrefix("wn:")) else cache.get(path) ?: try {
        s.bridge.topShelf?.handler()?.handle(path.removePrefix("/topshelf/"))?.data?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()?.also { cache.put(path, it) }
    } catch (e: Exception) { null }
    fun nowPlaying(c: Context, name: String): ImageBitmap? = cache.get("np:$name") ?: try {
        NowPlayingService.handler(c).handle(name)?.data?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()?.also { cache.put("np:$name", it) }
    } catch (e: Exception) { null }
}

@Composable
fun rememberBitmap(key: Any, load: () -> ImageBitmap?): ImageBitmap? = produceState<ImageBitmap?>(null, key) {
    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { load() }
}.value

/** Text in Shore's type: CSS px sizes, letter-spacing in px. */
@Composable
fun Txt(
    text: String, size: Float, color: Color, weight: Int = 500, family: FontFamily? = null, spacing: Float = 0f,
    lineHeight: Float = 0f, modifier: Modifier = Modifier, shadow: Boolean = false, maxLines: Int = 1, translate: Boolean = true,
    align: androidx.compose.ui.text.style.TextAlign? = null, fit: Boolean = false,
) {
    val c = LocalContext.current
    // fit: shrink a one-line label (down to 72%) instead of cutting it with an ellipsis.
    var k by androidx.compose.runtime.remember(text, size) { mutableStateOf(1f) }
    Text(if (translate) T(text) else text, modifier, maxLines = maxLines, overflow = if (fit && k > .72f) TextOverflow.Clip else TextOverflow.Ellipsis, softWrap = maxLines > 1,
        onTextLayout = { if (fit && it.didOverflowWidth && k > .72f) k -= .07f },
        style = TextStyle(textAlign = align ?: androidx.compose.ui.text.style.TextAlign.Unspecified, color = color, fontSize = (size * k).sp, fontWeight = FontWeight(weight), fontFamily = family ?: Fonts.family(c, "manrope"),
            letterSpacing = spacing.sp, lineHeight = if (lineHeight > 0) lineHeight.sp else (size * 1.2f).sp,
            shadow = if (shadow) androidx.compose.ui.graphics.Shadow(Color(0x66000000), Offset(0f, 1f), 4f) else null))
}

/** A full-screen photo (wallpaper, album backdrop). Coil decodes and crossfades. */
@Composable
fun Photo(model: Any?, modifier: Modifier = Modifier.fillMaxSize(), fade: Int = 300) {
    val c = LocalContext.current
    AsyncImage(ImageRequest.Builder(c).data(model).crossfade(fade).build(), null, modifier, contentScale = ContentScale.Crop)
}

/**
 * A pre-blurred full-screen layer seen through this shape, aligned with the screen (the web's .mat-img / .ph-field).
 * The layer is drawn at the node's negative root offset, so it lines up with the photo behind at no runtime blur cost.
 */
/** The 1920 x 1080 stage that glass samples against: Home itself, or the scaled Home inside a Settings preview. */
class StageRef { var at: androidx.compose.ui.layout.LayoutCoordinates? = null }
val LocalStage = androidx.compose.runtime.staticCompositionLocalOf { StageRef() }
fun Modifier.stage(ref: StageRef): Modifier = this.onGloballyPositioned { ref.at = it }

fun Modifier.glass(layer: ImageBitmap?, radius: Dp, veil: Color = Color.Transparent): Modifier = composed {
    val stage = LocalStage.current
    var at by androidx.compose.runtime.remember { mutableStateOf(Offset.Zero) }
    this.onGloballyPositioned { c -> stage.at?.takeIf { it.isAttached }?.let { at = it.localPositionOf(c, Offset.Zero) } }.drawBehind {
        val r = CornerRadius(radius.toPx())
        val clip = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, r)) }
        drawContext.canvas.save()
        drawContext.canvas.clipPath(clip)
        if (layer != null) {
            val full = 1920.dp.toPx()
            drawImage(layer, IntOffset.Zero, IntSize(layer.width, layer.height),
                IntOffset(-at.x.toInt(), -at.y.toInt()), IntSize(full.toInt(), (full * 9 / 16).toInt()))
        }
        if (veil.alpha > 0) drawRect(veil)
        drawContext.canvas.restore()
        // One edge: a top hairline that follows the radius.
        drawRoundRect(Brush.verticalGradient(0f to Color(0x3DFFFFFF), 2f / size.height to Color.Transparent), cornerRadius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
    }
}

/** The focus plate: a light gradient at 170° with an inset top edge (--plate / --lift). */
fun Modifier.plate(on: Float, ink: Ink, photo: Boolean, radius: Dp, lift: Boolean = false): Modifier = if (on <= 0f) this else this.drawBehind {
    val r = CornerRadius(radius.toPx())
    val brush = if (photo) Brush.linearGradient(
        0f to Color.White.copy(alpha = (if (lift) .44f else .30f) * on), .58f to Color.White.copy(alpha = (if (lift) .27f else .16f) * on),
        1f to Color.White.copy(alpha = (if (lift) .34f else .22f) * on), start = Offset(size.width * .4f, 0f), end = Offset(size.width * .6f, size.height))
    else androidx.compose.ui.graphics.SolidColor((if (lift) ink.lift else ink.plate).copy(alpha = (if (lift) ink.lift else ink.plate).alpha * on))
    drawRoundRect(brush, cornerRadius = r)
    if (photo) drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = .34f * on), 1.5f / size.height to Color.Transparent), cornerRadius = r,
        style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
}

/** Fades the content's edges (the Dock and List masks): a horizontal or vertical alpha ramp. */
fun Modifier.fadeEdges(start: Boolean, end: Boolean, ramp: Dp, horizontal: Boolean, floor: Float = .2f): Modifier =
    if (!start && !end) this else this.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val len = if (horizontal) size.width else size.height
        val f = ramp.toPx() / len
        val a = Color.Black; val b = Color.Black.copy(alpha = floor)
        val stops = arrayOf(0f to (if (start) b else a), f to a, 1f - f to a, 1f to (if (end) b else a))
        drawRect(if (horizontal) Brush.horizontalGradient(*stops) else Brush.verticalGradient(*stops), blendMode = BlendMode.DstIn)
    }

/**
 * An app's mark: Shore's bundled single-colour logo for known brands (Icon style Shore), otherwise the installed icon
 * through AppIconHandler; initials when neither loads. Inputs use the HDMI mark.
 */
@Composable
fun AppMark(s: Shore, a: AppEntry, w: Dp, h: Dp, color: Color, modifier: Modifier = Modifier, glyph: Dp = h) {
    if (a.folder) { Box(modifier) { FolderMark(s, a.id, w, h, color) }; return }
    val c = LocalContext.current
    val choice = s.iconFor[a.id] ?: ""
    val style = s.v("istyle")
    val mark = when {
        choice.startsWith("mark:") -> choice.removePrefix("mark:")
        choice.isNotEmpty() -> ""
        a.input -> "hdmi"
        style == "shore" && a.brand.isNotEmpty() -> a.brand
        style == "mono" && a.brand.isNotEmpty() && a.pkg.isEmpty() -> a.brand
        else -> ""
    }
    Box(modifier.size(w, h), contentAlignment = Alignment.Center) {
        if (mark.isNotEmpty()) {
            AsyncImage(ImageRequest.Builder(c).data(Catalog.markAsset(mark)).build(), null, Modifier.size(w, minOf(h, glyph)),
                contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(color))
        } else {
            val pkg = a.pkg.ifEmpty { a.id }
            val mono = choice == "mono" || (choice.isEmpty() && style == "mono")
            val pack = s.ipack
            val bmp = rememberBitmap("$pack$mono$pkg") {
                if (mono) Bitmaps.appIcon(c, "mono/${pack.ifEmpty { "_" }}/$pkg.png")
                else (if (pack.isNotEmpty()) Bitmaps.appIcon(c, "pack/$pack/$pkg.png") else null) ?: Bitmaps.appIcon(c, "$pkg.png")
            }
            if (bmp != null) Image(bmp, null, Modifier.requiredSize(h, h).clip(RoundedCornerShape(h * .22f)), contentScale = ContentScale.Fit,
                colorFilter = if (mono) ColorFilter.tint(color) else null)
            else Txt(a.name.split(' ').take(2).joinToString("") { it.take(1) }.uppercase(), (h.value * .5f), color, 600, translate = false)
        }
    }
}

/** A bundled single-colour brand or device mark, tinted. */
@Composable
fun MarkIcon(mark: String, color: Color, w: Dp, h: Dp) {
    val c = LocalContext.current
    AsyncImage(ImageRequest.Builder(c).data(Catalog.markAsset(mark)).build(), null, Modifier.size(w, h), contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(color))
}

/** Remote focus moves at the tier's pace: 180 ms eased, none on Potato. */
@Composable
fun animated(target: Float, s: Shore, ms: Int = 180): Float =
    animateFloatAsState(target, if (s.potato) tween(0) else tween(ms, easing = ShoreEase), label = "f").value

/** Home's background: the photo, or Light and Dark grounds. */
@Composable
fun Backdrop(s: Shore, w: Wall = s.wallOf()) {
    val c = LocalContext.current
    if (!s.photo) { Box(Modifier.fillMaxSize().background(s.ink.ground)); return }
    if (w.video && !s.potato) VideoWall(Catalog.image(c, w.src).toString(), Catalog.image(c, w.thumb))
    else Photo(Catalog.image(c, if (w.gif && s.calm) w.thumb else w.src), fade = if (s.potato) 0 else 400)
}

/** MP4 wallpapers play muted and looped in hardware (VideoView behind Compose). */
@Composable
fun VideoWall(src: String, still: Any) {
    Photo(still)
    androidx.compose.ui.viewinterop.AndroidView({ ctx ->
        android.widget.VideoView(ctx).apply {
            setOnPreparedListener { it.isLooping = true; it.setVolume(0f, 0f); start() }
            setOnErrorListener { _, _, _ -> true }
            setVideoURI(android.net.Uri.parse(if (src.startsWith("file:///android_asset")) src else "file://$src"))
        }
    }, Modifier.fillMaxSize())
}

/** Sheets: one matte layer over the blurred photo, or the flat ground (.sheet, .sheet-bg, .sheet-veil). */
@Composable
fun SheetGround(s: Shore) {
    val c = LocalContext.current
    Box(Modifier.fillMaxSize().background(if (s.photo) Color(0xFF0F1416) else s.ink.ground)) {
        if (s.photo) {
            Photo(Catalog.image(c, Catalog.panel(s.wallOf())), fade = 0)
            Box(Modifier.fillMaxSize().background(Color(0x6B080C0E)))
        }
    }
}

/** The 12- or 24-hour clock: no seconds unless chosen, a small am/pm mark. */
fun clockText(s: Shore): Pair<String, String> {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = s.minute }
    val h = cal.get(java.util.Calendar.HOUR_OF_DAY); val m = cal.get(java.util.Calendar.MINUTE)
    val sec = if (s.on("csec")) ":%02d".format(cal.get(java.util.Calendar.SECOND)) else ""
    return if (s.v("cformat") == "24") "%02d:%02d%s".format(h, m, sec) to ""
    else "%d:%02d%s".format(if (h % 12 == 0) 12 else h % 12, m, sec) to if (h < 12) "AM" else "PM"
}

/** The hint row at the bottom of sheets: an OK key cap and what it does. */
@Composable
fun OkHint(s: Shore, text: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp, 30.dp).drawBehind {
            drawRoundRect(s.ink.mute, cornerRadius = CornerRadius(15.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f.dp.toPx()))
        }, contentAlignment = Alignment.Center) { Txt("OK", 16f, s.ink.mute, 600, translate = false) }
        Box(Modifier.size(16.dp))
        Txt(text, 26f, s.ink.mute)
    }
}

fun Modifier.at(x: Float, y: Float) = this.offset(x.dp, y.dp)
