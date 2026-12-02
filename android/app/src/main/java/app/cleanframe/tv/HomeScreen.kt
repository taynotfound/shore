package app.cleanframe.tv

import androidx.compose.foundation.Image
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Home: the clock, the top-right (Dock) or bottom-right (List) controls, and the apps. Focus alone never launches. */
class HomeScreen : Screen() {
    override val sheet = false
    var zone by mutableStateOf("apps") // apps, utils, inputs
    var i by mutableIntStateOf(0)
    var u by mutableIntStateOf(0)
    var ii by mutableIntStateOf(0)
    var r by mutableIntStateOf(0)
    var listFirst by mutableIntStateOf(0)  // List: the first row in view; focus moves between the 2nd and 4th before it scrolls

    fun utils(s: Shore): List<String> = if (s.kids) listOf("art", "settings") else listOfNotNull(
        "art", "apps", "settings", if (Ha.shown(s)) "ha" else null,
        if (Info.musicAvailable(s)) "music" else null) // music last, so the other buttons keep their places

    fun label(id: String) = when (id) { "music" -> "Music"; "art" -> "Screensaver"; "apps" -> "All apps"; "settings" -> "Settings"; else -> "Smart home" }
    fun icon(id: String) = when (id) { "music" -> "music"; "art" -> "art"; "apps" -> "apps"; "settings" -> "settings"; else -> "house" }

    /** Called when Shore comes back to the front or Home is pressed: keep the selected app, leave the controls. */
    fun reset(s: Shore) { zone = "apps"; i = s.visibleHome.indexOf(s.lastApp).coerceAtLeast(0) }

    override fun key(s: Shore, k: String) {
        val apps = s.visibleHome; val ut = utils(s); val list = s.v("layout") == "list"; val row = s.inputRow
        i = i.coerceIn(0, (apps.size - 1).coerceAtLeast(0)); u = u.coerceIn(0, ut.size - 1)
        if (k.startsWith("char:")) { s.push(SearchScreen(k.removePrefix("char:"))); return }
        // Console: the round buttons sit under the tiles, so Down reaches them and Up comes back.
        if (s.v("layout") == "console") when {
            zone == "apps" && k == "down" -> { zone = "utils"; return }
            zone == "apps" && k == "up" -> return
            zone != "apps" && k == "up" -> { zone = "apps"; return }
            zone != "apps" && k == "down" -> return
        }
        val R = s.recsFor(apps.getOrNull(i))
        if (zone == "recs" && R == null) zone = "apps"
        when (zone) {
            "recs" -> { val W = R!!.items; r = r.coerceIn(0, W.size - 1); when (k) {
                "left" -> if (r > 0) r--
                "right" -> if (r < W.size - 1) r++
                "up", "back" -> zone = "apps"
                "ok" -> openRec(s, apps[i], W[r])
            } }
            "apps" -> when (k) {
                (if (list) "up" else "left") -> if (i > 0) i--
                (if (list) "down" else "right") -> if (i < apps.size - 1) i++
                (if (list) "right" else "up") -> zone = if (!list && row.isNotEmpty()) "inputs" else "utils"
                "ok" -> apps.getOrNull(i)?.let { s.launch(it) }
                "hold" -> apps.getOrNull(i)?.takeIf { it !in s.recentApps }?.let { id -> s.guarded { quick(s, id) } }
                "back" -> s.push(MessageScreen.leave())
                "down" -> if (!list && R != null) { zone = "recs"; r = 0 }
            }
            "inputs" -> when (k) {
                "left" -> if (ii > 0) ii--
                "right" -> if (ii < row.size - 1) ii++
                "up" -> zone = "utils"
                "down", "back" -> zone = "apps"
                "ok" -> row.getOrNull(ii)?.let { s.launch(it) }
                "hold" -> row.getOrNull(ii)?.let { id -> s.guarded { quick(s, id) } }
            }
            else -> when (k) {
                (if (list) "up" else "left") -> if (u > 0) u--
                (if (list) "down" else "right") -> if (u < ut.size - 1) u++
                (if (list) "left" else "down"), "back" -> zone = if (!list && row.isNotEmpty() && k == "down") "inputs" else "apps"
                "ok" -> when (ut[u]) {
                    "music" -> s.push(MusicScreen())
                    "art" -> s.push(SaverScreen())
                    "apps" -> s.push(AllAppsScreen())
                    "settings" -> s.guarded { s.push(SettingsScreen()) }
                    "ha" -> s.push(SmartHomeScreen())
                }
                // Holding OK on Settings opens the TV's own settings, behind the same PIN.
                "hold" -> if (ut[u] == "art") s.push(DetailScreen("sleep")) else if (ut[u] == "settings") s.guarded { if (!s.bridge.settings()) s.error = "Couldn’t open the TV’s settings." }
            }
        }
    }

    /** Quick actions: a long OK on a Home tile. Move and Remove go through Apps on Home, which has undo. */
    private fun quick(s: Shore, id: String) {
        val a = s.app(id) ?: return
        val icon: (Shore) -> Unit = { it.push(SettingsScreen()); it.push(DetailScreen("appicon", app = id)) }
        if (a.folder) { s.push(MessageScreen(s.nameOf(a), "Quick actions", listOf(
            "Open" to { it: Shore -> it.launch(id) }, "Rename" to { it: Shore -> it.push(FolderPickScreen("", rename = id)) },
            "Move" to { it: Shore -> editor(it, id, false) }, "Ungroup" to { it: Shore -> it.ungroup(id) }))); return }
        s.push(MessageScreen(s.nameOf(a), "Quick actions", if (a.input) listOf(
            "Switch" to { it: Shore -> it.launch(id) }, "Rename" to { it: Shore -> it.push(SettingsScreen()); it.push(DetailScreen("inputname", id)) },
            "Icon" to icon, "Hide from Home" to { it: Shore -> it.hidein = it.hidein + id; it.save() })
        else listOfNotNull("Open" to { it: Shore -> it.launch(id) },
            "Move" to { it: Shore -> editor(it, id, false) }, if (id in s.home) "Folder" to { it: Shore -> it.push(FolderPickScreen(id)) } else null,
            "Icon" to icon, "Remove" to { it: Shore -> editor(it, id, true) },
            if (a.pkg.isNotEmpty()) "App info" to { it: Shore -> if (!it.bridge.appInfo(a.pkg)) it.error = "Couldn’t open App info." } else null)))
    }
    /** Continue watching or a Top Shelf item, through the owning app's PIN. Shelf links fall back to launching the app. */
    private fun openRec(s: Shore, id: String, it: Info.Rec) {
        val pkg = if (it.watch.isNotEmpty()) Info.watch.firstOrNull { w -> w.id == it.watch }?.pkg else s.app(id)?.pkg
        val owner = s.lock.apps.firstOrNull { s.app(it)?.pkg == pkg }
        if (owner != null && s.lock.pin.isNotEmpty() && s.unlockedApp != owner) { s.push(PinScreen(s.app(owner)?.let(s::nameOf) ?: "") { s.unlockedApp = owner; openRec(s, id, it) }); return }
        s.unlockedApp = ""
        when {
            it.watch.isNotEmpty() -> if (!WatchNext.get(s.ctx).open(it.watch)) s.error = "This app isn’t installed on this TV."
            pkg != null && it.url.isNotEmpty() && s.bridge.openLink(it.url, pkg) -> {}
            else -> s.launch(id)
        }
    }
    private fun editor(s: Shore, id: String, remove: Boolean) {
        val e = EditorScreen(); e.i = s.home.indexOf(id).coerceAtLeast(0); s.push(e)
        if (remove) { e.part = "remove"; e.key(s, "ok") } else { e.lifted = s.home; e.liftedFrom = e.i }
    }

    @Composable
    override fun Draw(s: Shore) = HomeView(s, this, preview = false)

    @Composable
    fun Utils(s: Shore, vertical: Boolean, preview: Boolean) {
        val ut = utils(s)
        UtilButtons(s, ut.map { icon(it) to label(it) }, if (!preview && zone == "utils") u else -1, vertical)
    }

}

/**
 * Home's quiet controls (.quiet-utils): icon and label at 66 %, the focused one at full strength over a glass lens
 * (Glass focus on a photo) or a soft pill. Icons only: 64 px buttons, the focused one's name in its own caption.
 */
@Composable
fun UtilButtons(s: Shore, items: List<Pair<String, String>>, focus: Int, vertical: Boolean) {
    val ink = s.ink; val mode = s.v("controls"); val c = LocalContext.current; val w = s.wallOf()
    val lens = s.photo && s.v("focus") == "glass"
    val layer = rememberBitmap("U" + w.id + s.v("material")) { if (lens) Bitmaps.asset(c, Catalog.material(w, s.v("material")), 2) else null }
    val content: @Composable () -> Unit = {
        items.forEachIndexed { n, (icon, label) ->
            val on = n == focus
            val a = animated(if (on) 1f else 0f, s, 140)
            Box(Modifier.height(64.dp).padding(vertical = 2.dp).then(
                if (lens && on) Modifier.glass(layer, 30.dp, Color(0x1F0C0A08)) else Modifier.background(ink.ink.copy(alpha = if (lens) 0f else .16f * a), RoundedCornerShape(30.dp)))) {
                Row(Modifier.fillMaxHeight().then(if (mode == "icons") Modifier.width(64.dp) else Modifier.padding(horizontal = 14.dp)).alpha(.66f + .34f * a),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                    if (mode != "text" && !vertical) Icon(icon, ink.ink, 32.dp, 1.8f)
                    if (mode != "icons") Txt(label, 28f, ink.ink, s.textWeight(500), s.homeFamily(), -.2f, 36f, Modifier.widthIn(max = 560.dp), shadow = s.photo)
                    if (mode != "text" && vertical) Icon(icon, ink.ink, 32.dp, 1.8f)
                }
            }
        }
    }
    if (vertical) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    else Row(horizontalArrangement = Arrangement.spacedBy(if (mode == "icons") 16.dp else 20.dp)) { content() }
}

/** Icons only: the focused control's name (.util-focus-label), 28 px, under the row or beside the column. */
@Composable
fun UtilFocusLabel(s: Shore, label: String, x: Float, y: Float, vertical: Boolean) {
    val ink = s.ink
    if (vertical) Box(Modifier.at(0f, y - 18f).width(x.dp), contentAlignment = Alignment.TopEnd) { Txt(label, 28f, ink.ink, s.textWeight(500), s.homeFamily(), -.2f, 36f, shadow = s.photo) }
    else Box(Modifier.at(x - 300f, y).width(600.dp), contentAlignment = Alignment.TopCenter) { Txt(label, 28f, ink.ink, s.textWeight(500), s.homeFamily(), -.2f, 36f, shadow = s.photo) }
}

/** The Dock's box on the stage, as dockGeom() in main.js: left, top and width. */
fun dockBox(s: Shore, n: Int, lifted: Boolean): Triple<Float, Float, Float> {
    val (tw, th, pitch) = when { s.shelf -> Triple(288f, 250f, 296f); s.v("apps") == "text" -> Triple(288f, 104f, 296f); s.v("apps") == "icons" -> Triple(176f, 144f, 184f); else -> Triple(288f, 200f, 296f) }
    val dw = (n * pitch - (pitch - tw) + 32f).coerceIn(tw + 32f, 1728f)
    return Triple((1920f - dw) / 2, if (lifted) 400f else 908f - th - 32f, dw)
}

/** Home's look, also drawn small as the Settings preview. */
@Composable
fun HomeView(s: Shore, h: HomeScreen, preview: Boolean) {
    val ink = s.ink; val list = s.v("layout") == "list"; val w = s.wallOf()
    val stage = androidx.compose.runtime.remember { StageRef() }
    androidx.compose.runtime.CompositionLocalProvider(LocalStage provides stage) { Box(Modifier.fillMaxSize().stage(stage)) {
        Backdrop(s, w)
        if (!preview) WeatherFx(s)
        if (s.v("layout") == "dock" || s.v("layout") == "console") AppGlow(s, s.visibleHome.getOrNull(h.i)?.let { s.app(it) })
        if (!preview) Fireworks(s)
        if (s.shelf && !preview) {
            val pkgs = s.visibleHome.mapNotNull { s.app(it)?.takeIf { a -> !a.input }?.pkg?.takeIf { p -> p.isNotEmpty() } }.distinct()
            LaunchedEffect(pkgs) { s.bridge.topShelf(org.json.JSONArray(pkgs).toString()) }
            Hero(s, h, if (s.v("layout") == "stage") 600f else 380f)
        }
        if (s.photo) {
            if (list) {
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(if (w.light) 0x570A0806 else 0x420A0806), .5f to Color(if (w.light) 0x3D0A0806 else 0x290A0806), 1f to Color(if (w.light) 0x240A0806 else 0x140A0806))))
                Box(Modifier.at(0f, 600f).size(1920.dp, 480.dp).background(Brush.verticalGradient(0f to Color.Transparent, .55f to Color(0x420A0806), 1f to Color(0x660A0806))))
            } else {
                Box(Modifier.at(0f, 560f).size(1920.dp, 520.dp).background(Brush.verticalGradient(0f to Color.Transparent, .7f to Color(0x6B040A0C), 1f to Color(0x85040A0C))))
                Box(Modifier.size(1920.dp, 300.dp).background(Brush.verticalGradient(0f to Color(if (w.light) 0x6B040A0C else 0x52040A0C), .5f to Color(0x24040A0C), 1f to Color.Transparent)))
            }
        }
        Night(s)
        val console = s.v("layout") == "console"; val stage = s.v("layout") == "stage"
        if (!stage) Caption(s, list || console)
        if (stage) {
            val shown = animated(if (s.idleHidden && !preview) 0f else 1f, s, 400)
            Box(Modifier.alpha(shown)) { StageHome(s, h, preview) }
            if (!preview && (h.zone == "apps" || h.zone == "recs")) Box(Modifier.alpha(shown)) { RecsRow(s, h) }
        } else if (console) {
            val shown = animated(if (s.idleHidden && !preview) 0f else 1f, s, 400)
            Box(Modifier.alpha(shown)) { ConsoleHome(s, h, preview) }
        } else if (list) {
            val shown = animated(if (s.idleHidden && !preview) 0f else 1f, s, 400)
            Box(Modifier.at(0f, 0f).size(1780.dp, 1000.dp).alpha(shown), contentAlignment = Alignment.BottomEnd) { h.Utils(s, true, preview) }
            if (!preview && h.zone == "utils" && s.v("controls") == "icons") { val n = h.utils(s).size
                Box(Modifier.alpha(shown)) { UtilFocusLabel(s, h.label(h.utils(s).getOrElse(h.u) { "" }), 1700f, 1000f - n * 68f + 4f + h.u * 68f + 32f, true) } }
            Box(Modifier.alpha(shown)) { ListApps(s, h, preview) }
        } else {
            val shown = animated(if (s.idleHidden && !preview) 0f else 1f, s, 400)
            Box(Modifier.at(0f, 72f).size(1808.dp, 64.dp).alpha(shown), contentAlignment = Alignment.TopEnd) { h.Utils(s, false, preview) }
            if (!preview && h.zone == "utils" && s.v("controls") == "icons") { val n = h.utils(s).size
                Box(Modifier.alpha(shown)) { UtilFocusLabel(s, h.label(h.utils(s).getOrElse(h.u) { "" }), 1808f - n * 80f + 16f + h.u * 80f + 32f, 140f, false) } }
            if (s.inputRow.isNotEmpty()) Box(Modifier.alpha(shown)) { InputRow(s, h, preview) }
            Box(Modifier.alpha(shown)) { Dock(s, h, preview) }
            if (!preview && (h.zone == "apps" || h.zone == "recs" || s.watchRow)) Box(Modifier.alpha(shown)) { RecsRow(s, h) }
        }
        if (!preview) s.error?.let { Box(Modifier.at(140f, 1000f)) { Txt(it, 28f, ink.warn, shadow = true) } }
    }}
}

/** Night mode: a dark layer during the chosen hours, or always. */
@Composable
fun Night(s: Shore) {
    if (!Info.night(s)) return
    val a = when (s.v("ndim")) { "soft" -> .25f; "strong" -> .6f; else -> .42f }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = a)))
}

@Composable
private fun Caption(s: Shore, list: Boolean) {
    val ink = s.ink; val (time, ampm) = clockText(s)
    val size = when (s.v("csize")) { "medium" -> 72f; "large" -> 112f; "huge" -> 168f; else -> 48f }
    val weight = when (s.v("cweight")) { "thin" -> 200; "light" -> 300; "regular" -> 400; "bold" -> 700; else -> Fonts.role(s.v("font"), 2).weight }
    val center = s.v("cpos") == "center" && !list
    val col: @Composable () -> Unit = {
        Column(horizontalAlignment = if (list) Alignment.End else if (center) Alignment.CenterHorizontally else Alignment.Start) {
            Row(verticalAlignment = Alignment.Bottom) {
                Txt(time, size, ink.ink, weight, s.homeFamily(), -size / 32f, size * 4 / 3, shadow = s.photo, translate = false)
                if (ampm.isNotEmpty()) Txt(ampm, size * .42f, ink.ink.copy(alpha = .78f), 500, s.homeFamily(), modifier = Modifier.padding(start = (size * .2f).dp, bottom = (size * .42f).dp), translate = false)
            }
            val lineInk = if (s.photo) Color(0xE0FFFFFF) else ink.mute
            // The first line (.cap-date): 28 px, the weather icon before the temperature.
            val cap = Info.capDate(s)
            if (cap != null) Row(Modifier.widthIn(max = 1040.dp).alpha(.86f), verticalAlignment = Alignment.CenterVertically) {
                val capWeight = s.textWeight(Fonts.role(s.v("font"), 1).weight)
                if (cap.before.isNotEmpty()) Txt(cap.before, 28f, lineInk, capWeight, s.homeFamily(), -.2f, 36f, shadow = s.photo, translate = false)
                if (cap.icon.isNotEmpty()) Icon("w-" + cap.icon, lineInk, 32.dp, 1.7f, Modifier.padding(end = 8.dp))
                if (cap.after.isNotEmpty()) Txt(cap.after, 28f, lineInk, capWeight, s.homeFamily(), -.2f, 36f, shadow = s.photo, translate = false)
            }
            // The other lines are .cap-date too: what's playing, the sleep timer, ad blocking, the next event.
            Info.extras(s).forEach { (icon, text) ->
                Row(Modifier.widthIn(max = 1040.dp).alpha(.86f), verticalAlignment = Alignment.CenterVertically) {
                    when (icon) {
                        "" -> {}
                        "wave" -> LevelMeter(lineInk, !s.potato, Modifier.padding(end = 12.dp))
                        else -> Icon(icon, lineInk, 32.dp, 1.7f, Modifier.padding(end = 8.dp))
                    }
                    Txt(text, 28f, lineInk, s.textWeight(Fonts.role(s.v("font"), 1).weight), s.homeFamily(), -.2f, 36f, shadow = s.photo, translate = false)
                }
            }
            Widgets(s, lineInk, list)
            // .cap-news: one headline, the source first, at most two lines.
            if (s.on("cnews") && Info.news.isNotEmpty()) Txt(Info.news, 26f, (if (s.photo) Color.White else ink.ink).copy(alpha = if (Info.night(s)) .7f else .84f), 500,
                s.homeFamily(), 0f, 34f, Modifier.padding(top = 6.dp).widthIn(max = (if (list) 760 else if (center) 900 else 820).dp), shadow = s.photo, maxLines = 2, translate = false,
                align = if (list) androidx.compose.ui.text.style.TextAlign.End else if (center) androidx.compose.ui.text.style.TextAlign.Center else null)
        }
    }
    when {
        list -> Box(Modifier.at(0f, 72f).size(1780.dp, 400.dp), contentAlignment = Alignment.TopEnd) { col() }
        center -> Box(Modifier.at(0f, 72f).size(1920.dp, 400.dp), contentAlignment = Alignment.TopCenter) { col() }
        else -> Box(Modifier.at(140f, 72f)) { col() }
    }
}

/** The Widgets add-on (addons/widgets.css): small cards under the clock for the forecast, upcoming events and Smart home. */
@Composable
private fun Widgets(s: Shore, fg: Color, list: Boolean) {
    val days = Info.widgetDays(s); val evs = Info.widgetEvents(s); val home = Info.widgetHome(s)
    if (days.isEmpty() && evs.isEmpty() && home.isEmpty()) return
    val card = Modifier.widthIn(max = 440.dp).background(Color(0x570A0C0E), RoundedCornerShape(26.dp)).padding(horizontal = 24.dp, vertical = 16.dp)
    val weight = s.textWeight(500); val fam = s.homeFamily()
    Row(Modifier.padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(16.dp, if (list) Alignment.End else Alignment.Start), verticalAlignment = Alignment.Top) {
        if (days.isNotEmpty()) Row(card, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            days.forEach { (name, icon, hi, lo) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt(name, 22f, fg.copy(alpha = fg.alpha * .78f), weight, fam, lineHeight = 32f, translate = false)
                    if (icon.isNotEmpty()) Icon("w-$icon", fg, 30.dp, 1.7f)
                    Row { Txt("$hi°", 24f, fg, weight, fam, -.1f, 32f, translate = false); Txt("$lo°", 24f, fg.copy(alpha = fg.alpha * .6f), weight, fam, -.1f, 32f, Modifier.padding(start = 8.dp), translate = false) }
                }
            }
        }
        if (evs.isNotEmpty()) Column(card, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            evs.take(3).forEach { e ->
                Row(Modifier.widthIn(max = 392.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Txt(Info.eventWhen(s, e.optLong("start"), e.optBoolean("allDay")), 24f, fg, 600, fam, -.1f, 32f, translate = false)
                    Txt(e.optString("title"), 24f, fg, weight, fam, -.1f, 32f, translate = false)
                }
            }
        }
        if (home.isNotEmpty()) Column(card, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            home.forEach { (icon, text) ->
                Row(Modifier.widthIn(max = 392.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, fg, 30.dp, 1.7f); Txt(text, 24f, fg, weight, fam, -.1f, 32f, translate = false)
                }
            }
        }
    }
}

/** The level meter before what's playing (.wave in style.css): four bars that rise and fall, decoration only. */
@Composable
fun LevelMeter(color: Color, moving: Boolean, modifier: Modifier = Modifier, w: Float = 30f, h: Float = 22f, bar: Float = 4f) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "wave")
    val bars = listOf(900 to 0, 700 to 300, 1100 to 600, 800 to 150).map { (ms, lag) ->
        if (!moving) .45f else t.animateFloat(.25f, 1f, androidx.compose.animation.core.infiniteRepeatable(
            tween(ms, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse,
            androidx.compose.animation.core.StartOffset(lag)), label = "bar").value
    }
    Row(modifier.size(w.dp, h.dp), horizontalArrangement = Arrangement.spacedBy(((w - 4 * bar) / 3).dp), verticalAlignment = Alignment.Bottom) {
        bars.forEach { k -> Box(Modifier.width(bar.dp).height((h * k).dp).clip(RoundedCornerShape((bar / 2).dp)).background(color)) }
    }
}

/** The profile picture: the name's first letter on its own colour, or a person when there is no name. */
@Composable
fun Avatar(s: Shore, size: Float) {
    val name = s.profile
    Box(Modifier.size(size.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(PALETTE[Math.floorMod(name.hashCode(), PALETTE.size)])),
        contentAlignment = Alignment.Center) {
        if (name.isEmpty()) Icon("person", Color.White, (size * .56f).dp, 1.8f)
        else Txt(name.take(1).uppercase(), size * .44f, Color.White, 600, translate = false)
    }
}

/**
 * Stage: a row of small tiles along the top over the focused app's picks; the focused tile grows and its name sits beside it,
 * and an Open button waits under the picture. Buttons, profile and time sit top right.
 */
@Composable
private fun StageHome(s: Shore, h: HomeScreen, preview: Boolean) {
    val ink = s.ink; val apps = s.visibleHome
    val sel = h.i.coerceIn(0, (apps.size - 1).coerceAtLeast(0)); val onApps = h.zone == "apps" || h.zone == "recs" || preview
    val small = 120f; val big = 184f; val gap = 20f; val y = 150f
    // The focused tile is wider and its name takes room after it, so later tiles move right.
    val open = animated(if (onApps) 1f else 0f, s, 160)
    val name = if (h.zone == "apps" || preview) 300f else 0f
    val off = animated((sel - 3).coerceAtLeast(0) * (small + gap), s)
    // Ambient light in the focused app's colour, under the picture's own gradients; it breathes and drifts unless the TV is slow.
    val moving = !s.calm && !preview
    val t = if (moving) androidx.compose.animation.core.rememberInfiniteTransition(label = "stage").animateFloat(0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(9000, easing = androidx.compose.animation.core.LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "drift").value else .5f
    val focused = apps.getOrNull(sel)?.let(s::app)
    focused?.let { a ->
        val glow = androidx.compose.animation.animateColorAsState(tileColor(a), tween(500), label = "glow").value
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(glow.copy(alpha = .5f + .12f * t), glow.copy(alpha = .12f), Color.Transparent),
            center = androidx.compose.ui.geometry.Offset(1380f + 240f * t, 300f + 120f * t), radius = 1400f + 200f * t)))
    }
    // No picks to show: the app becomes the art. A huge faint mark drifts on the right, and the name stands as a wordmark.
    if (focused != null && s.recsFor(focused.id) == null && onApps) {
        val enter = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(focused.id) { enter.snapTo(0f); enter.animateTo(1f, tween(if (moving) 620 else 0, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
        val e = enter.value
        Box(Modifier.at(1020f - 60f * t, 260f).size(900.dp, 640.dp).alpha(.16f * e)
            .graphicsLayer { rotationZ = -8f + 4f * t; translationX = 80f * (1 - e) * density; val k = 1.1f - .1f * e; scaleX = k; scaleY = k }, contentAlignment = Alignment.Center) {
            AppMark(s, focused, 860.dp, 560.dp, Color.White)
        }
        Column(Modifier.at(140f, 380f).alpha(e).graphicsLayer { translationX = -48f * (1 - e) * density }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(88.dp).clip(RoundedCornerShape(22.dp)).background(tileColor(focused)), contentAlignment = Alignment.Center) { AppMark(s, focused, 60.dp, 40.dp, Color.White) }
                Box(Modifier.width(28.dp))
                Txt(s.nameOf(focused), 112f, Color.White, 700, s.homeFamily(), -3f, 124f, shadow = true, translate = false, fit = true)
            }
            if (focused.input || focused.pkg.isEmpty()) {
                Box(Modifier.height(12.dp))
                Txt(if (focused.input) "Input" else "Not installed on this TV", 30f, Color.White.copy(alpha = .72f), 500, s.homeFamily(), shadow = true)
            }
        }
    }
    apps.forEachIndexed { n, id ->
        val a = s.app(id) ?: return@forEachIndexed
        val focus = n == sel && onApps
        val f = animated(if (focus) 1f else 0f, s, 160)
        val x = 140f + n * (small + gap) - off + (if (n > sel) ((big - small) + name) * open else 0f)
        if (x > 1920f || x < -big) return@forEachIndexed
        val sz = small + (big - small) * f
        Box(Modifier.at(x, y).size(sz.dp).clip(RoundedCornerShape((20 + 8 * f).dp)).background(tileColor(a))
            .border((4 * f).dp, Color.White.copy(alpha = f), RoundedCornerShape((20 + 8 * f).dp)), contentAlignment = Alignment.Center) {
            AppMark(s, a, (sz * .6f).dp, (sz * .34f).dp, Color.White)
        }
        if (focus && name > 0f) Box(Modifier.at(x + big + 28f, y).size(260.dp, big.dp).alpha(f), contentAlignment = Alignment.CenterStart) {
            Txt(s.nameOf(a), 34f, Color.White, 600, s.homeFamily(), shadow = true, translate = false)
        }
    }
    // Open button under the hero title, while the row has focus.
    if (h.zone == "apps" && !preview) Box(Modifier.at(140f, 628f).height(72.dp).clip(RoundedCornerShape(36.dp)).background(Color.White).padding(horizontal = 56.dp), contentAlignment = Alignment.Center) {
        Txt("Open", 30f, Color(0xFF111111), 600, s.homeFamily())
    }
    if (!preview && (focused == null || s.recsFor(focused.id) == null)) InfoCards(s, 140f, 780f, 1640f)
    // Top right: the buttons, the profile and the time.
    val (time, ampm) = clockText(s)
    Box(Modifier.at(0f, 56f).size(1808.dp, 72.dp), contentAlignment = Alignment.CenterEnd) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            h.Utils(s, false, preview)
            Box(Modifier.width(28.dp)); Avatar(s, 56f); Box(Modifier.width(24.dp))
            Txt(time + if (ampm.isNotEmpty()) " $ampm" else "", 30f, Color.White, 500, s.homeFamily(), shadow = true, translate = false)
        }
    }
}

/** Console tile colours: the brand's own colour, an even palette for other apps, slate for inputs. */
private val BRAND_COLORS = mapOf("stremio" to 0xFF6C4BE0, "netflix" to 0xFFD20812, "disneyplus" to 0xFF0F3BC4, "youtube" to 0xFFE8002E,
    "appletv" to 0xFF2A2A2E, "primevideo" to 0xFF0A8FC4, "abciview" to 0xFF00968C, "sbs" to 0xFF1F2A44, "applemusic" to 0xFFE8263F,
    "spotify" to 0xFF169C46, "hbomax" to 0xFF4E1FA6, "tubi" to 0xFFE5420B, "joyn" to 0xFF2B2B33, "waipu" to 0xFF2A62D8, "twitch" to 0xFF7B3CE6,
    "ard" to 0xFF003480, "zdf" to 0xFFE06A0C, "arte" to 0xFFD9531E)
private val PALETTE = listOf(0xFF2F7DE1, 0xFFE0533D, 0xFF2BA36B, 0xFFE59A1A, 0xFF8A4FD8, 0xFF1FA3B5, 0xFFD6457F, 0xFF5866D6)
fun tileColor(a: AppEntry) = Color(when {
    a.input -> 0xFF3A4250
    a.brand.isNotEmpty() -> BRAND_COLORS[a.brand] ?: PALETTE[Math.floorMod(a.brand.hashCode(), PALETTE.size)]
    else -> PALETTE[Math.floorMod(a.id.hashCode(), PALETTE.size)] })
private val BUTTON_COLORS = mapOf("art" to Color(0xFF2F7DE1), "apps" to Color(0xFFF07E1B), "settings" to Color(0xFF6B7280),
    "ha" to Color(0xFF22A86A), "music" to Color(0xFFE8335A))

/**
 * Console: big square tiles in one row with the focused name above, and round buttons centred underneath.
 * Inspired by the Switch-style theme of axon-launcher (github.com/axon05/axon-launcher).
 */
@Composable
private fun ConsoleHome(s: Shore, h: HomeScreen, preview: Boolean) {
    val ink = s.ink; val apps = s.visibleHome; val light = s.v("bg") == "light"
    val size = 272f; val pitch = 304f; val y = 300f
    if (s.photo) Box(Modifier.fillMaxSize().background(Color(0x8C000000)))
    val sel = h.i.coerceIn(0, (apps.size - 1).coerceAtLeast(0))
    val visible = 5
    val first = (sel - visible + 2).coerceIn(0, (apps.size - visible).coerceAtLeast(0))
    val off = animated(first * pitch, s)
    val total = apps.size * pitch - (pitch - size)
    val left = if (total <= 1640f) (1920f - total) / 2 else 140f
    val pulse = if (s.calm || preview) 0f else androidx.compose.animation.core.rememberInfiniteTransition(label = "ring").animateFloat(0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "ring").value
    val ring = androidx.compose.ui.graphics.lerp(Color(0xFF33C3F0), Color(0xFFB4F0FF), pulse)
    val card = if (light) Color(0xFFFFFFFF) else Color(0xFF26292F)
    val onApps = h.zone == "apps" || preview
    Box(Modifier.at(0f, y - 96f).size(1920.dp, (size + 136f).dp).fadeEdges(first > 0 && total > 1640f, first + visible < apps.size, 140.dp, true, 0f)) {
        apps.forEachIndexed { n, id ->
            val a = s.app(id) ?: return@forEachIndexed
            val focus = onApps && n == sel
            val f = animated(if (focus) 1f else 0f, s, 140)
            val x = left + n * pitch - off
            if (focus) Box(Modifier.at(x - 120f, 20f).width((size + 240f).dp), contentAlignment = Alignment.Center) {
                Txt(s.nameOf(a), 30f, if (light) Color(0xFF0A7FB0) else ring, 600, s.homeFamily(), shadow = s.photo, translate = false)
            }
            Box(Modifier.at(x - 10f, 86f).size((size + 20f).dp).border((6 * f).dp, ring.copy(alpha = f), RoundedCornerShape(36.dp)))
            Box(Modifier.at(x, 96f).size(size.dp).graphicsLayer { val k = 1 + .03f * f; scaleX = k; scaleY = k }
                .clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(listOf(tileColor(a), tileColor(a).copy(alpha = .82f).compositeOver(Color.Black)))),
                contentAlignment = Alignment.Center) {
                // Brand marks, not TV banners: banners are 16:9 and crop badly into a square.
                AppMark(s, a, 160.dp, 88.dp, Color.White)
            }
        }
    }
    if (apps.isEmpty()) Box(Modifier.at(0f, y).size(1920.dp, size.dp), contentAlignment = Alignment.Center) { Txt("Home needs one app", 36f, ink.ink, 500) }
    Row(Modifier.at(140f, 64f), verticalAlignment = Alignment.CenterVertically) {
        Avatar(s, 88f)
        if (s.profile.isNotEmpty()) { Box(Modifier.width(20.dp)); Txt(s.profile, 30f, ink.ink, 600, s.homeFamily(), translate = false) }
    }
    // Bottom bar: a rule, the TV's name on the left, what OK does on the right.
    Box(Modifier.at(96f, 960f).size(1728.dp, 2.dp).background(ink.ink.copy(alpha = .14f)))
    Row(Modifier.at(140f, 984f), verticalAlignment = Alignment.CenterVertically) { Icon("tv", ink.mute, 32.dp, 1.8f); Box(Modifier.width(12.dp)); Txt(Info.deviceName(s.ctx), 24f, ink.mute, 500, translate = false) }
    Box(Modifier.at(0f, 980f).size(1780.dp, 44.dp), contentAlignment = Alignment.CenterEnd) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(ink.ink), contentAlignment = Alignment.Center) { Txt("OK", 15f, if (light) Color.White else Color.Black, 700, translate = false) }
            Box(Modifier.width(12.dp)); Txt(if (h.zone == "apps") "Open" else "Select", 24f, ink.ink, 500)
        }
    }
    // Round buttons, centred under the tiles; the focused one shows its name.
    val ut = h.utils(s); val bw = 104f; val gap = 40f
    val bl = (1920f - (ut.size * bw + (ut.size - 1) * gap)) / 2
    ut.forEachIndexed { n, id ->
        val focus = !preview && h.zone == "utils" && h.u == n
        val f = animated(if (focus) 1f else 0f, s, 140)
        val x = bl + n * (bw + gap)
        Box(Modifier.at(x - 8f, 640f).size((bw + 16f).dp).border((5 * f).dp, ring.copy(alpha = f), androidx.compose.foundation.shape.CircleShape))
        Box(Modifier.at(x, 648f).size(bw.dp).clip(androidx.compose.foundation.shape.CircleShape).background(BUTTON_COLORS[id] ?: card), contentAlignment = Alignment.Center) {
            Icon(h.icon(id), Color.White, 44.dp, 1.8f)
        }
        if (focus) Box(Modifier.at(x - 100f, 762f).width((bw + 200f).dp), contentAlignment = Alignment.Center) {
            Txt(h.label(id), 26f, ink.ink, 500, s.homeFamily(), shadow = s.photo)
        }
    }
    if (!preview) InfoCards(s, 140f, 808f, 1640f)
}

private data class DockMode(val tw: Float, val th: Float, val pitch: Float)

@Composable
private fun Dock(s: Shore, h: HomeScreen, preview: Boolean) {
    val c = LocalContext.current; val ink = s.ink; val apps = s.visibleHome; val w = s.wallOf()
    val m = when { s.shelf -> DockMode(288f, 250f, 296f); s.v("apps") == "text" -> DockMode(288f, 104f, 296f); s.v("apps") == "icons" -> DockMode(176f, 144f, 184f); else -> DockMode(288f, 200f, 296f) }
    val dh = m.th + 32; val top = animated(if (s.shelfLifted && !preview) 400f else 908f - dh, s)
    // As in the web: as wide as the tiles, centred, at most 1728 (96 to 1824); overflow scrolls under a fade.
    val dw = (apps.size * m.pitch - (m.pitch - m.tw) + 32f).coerceIn(m.tw + 32f, 1728f); val left = (1920f - dw) / 2
    val inner = dw - 32f; val visible = ((inner + m.pitch - m.tw) / m.pitch).toInt().coerceAtLeast(1)
    val sel = if (h.zone == "apps" || h.zone == "recs" || preview) h.i.coerceIn(0, (apps.size - 1).coerceAtLeast(0)) else h.i
    val first = (sel - visible + 2).coerceIn(0, (apps.size - visible).coerceAtLeast(0))
    val off = animated(first * m.pitch, s)
    val layer = rememberBitmap(w.id + s.v("material")) { if (s.photo) Bitmaps.asset(c, Catalog.material(w, s.v("material")), 2) ?: Bitmaps.asset(c, Catalog.panel(w), 2) else null }
    val veil = when { !s.photo -> ink.plate; s.v("dglass") == "clear" -> Color.Transparent; s.v("dglass") == "solid" -> Color(0x66080E12)
        s.v("material") == "tint" -> Color(if (w.light) 0x61080E12 else 0x4D080E12); s.v("material") == "frost" -> Color(0xFF0C0A08).copy(alpha = w.frostVeil)
        else -> Color(if (w.light) 0x45080E12 else 0x29080E12) }
    Box(Modifier.at(left, top).size(dw.dp, dh.dp).glass(layer, 48.dp, veil)) {
        Box(Modifier.at(16f, 0f).size(inner.dp, dh.dp).clip(RoundedCornerShape(0.dp))
            .fadeEdges(first > 0, first + visible < apps.size, 132.dp, true, .2f)) {
            apps.forEachIndexed { n, id ->
                val a = s.app(id) ?: return@forEachIndexed
                val focus = !preview && h.zone == "apps" && n == sel
                val f = animated(if (focus) 1f else 0f, s, 120)
                val selOnly = n == sel && !focus && !preview
                Box(Modifier.at(n * m.pitch - off, 16f).size(m.tw.dp, m.th.dp)
                    .plate(if (focus) f else if (selOnly) .35f else 0f, ink, s.photo, 32.dp)) {
                    Tile(s, a, m, focus, f)
                }
            }
        }
    }
    // Icons only: the focused app's name once, under its tile.
    if (s.v("apps") == "icons" && h.zone == "apps" && !preview) apps.getOrNull(sel)?.let { id ->
        Box(Modifier.at(left + 16f + sel * m.pitch - off - 232f, 932f).width((m.tw + 464).dp), contentAlignment = Alignment.Center) {
            Txt(s.app(id)?.let { s.nameOf(it) } ?: "", 36f, ink.ink, s.textWeight(Fonts.role(s.v("font"), 1).weight), s.homeFamily(), -.6f, 44f, shadow = s.photo, translate = false)
        }
    }
    if (apps.isEmpty()) Box(Modifier.at(left, top).size(dw.dp, dh.dp), contentAlignment = Alignment.Center) { Txt("Home needs one app", 36f, ink.ink, 500) }
}

/** Under the Dock: Continue watching for every app, or (Shelf) the focused app's recommendations. Cards are 16:9; the focused one's title shows below. */
@Composable
private fun RecsRow(s: Shore, h: HomeScreen) {
    val c = LocalContext.current; val ink = s.ink; val apps = s.visibleHome
    val R = s.recsFor(apps.getOrNull(h.i)) ?: return; val W = R.items
    val active = h.zone == "recs"; val r = if (active) h.r.coerceIn(0, W.size - 1) else 0; val head = s.watchRow
    val off = animated(((r - 2) * 376f).coerceIn(0f, (W.size * 376f - 24f - 1640f).coerceAtLeast(0f)), s)
    Box(Modifier.at(0f, if (head) 664f else 712f).size(1920.dp, 348.dp).alpha(animated(if (active) 1f else .72f, s))) {
        if (head) Box(Modifier.at(140f, 0f)) { Txt("Continue watching", 28f, ink.ink, 500, s.homeFamily(), shadow = s.photo) }
        Box(Modifier.at(0f, if (head) 52f else 16f).size(1920.dp, 216.dp).fadeEdges(off > 0, W.size * 376f - off > 1780f, 140.dp, true, 0f)) {
            W.forEachIndexed { n, it ->
                val f = animated(if (active && n == r) 1f else 0f, s, 140)
                Box(Modifier.at(140f + n * 376f - off, 0f).size(352.dp, 198.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Color(0x9E181A1E))) {
                    val img = rememberBitmap("rec:${it.card}") { if (it.card.isNotEmpty()) Bitmaps.rec(c, s, it.card) else null }
                    if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.BottomStart) { Txt(it.title, 28f, Color.White, 500, lineHeight = 34f, maxLines = 3, translate = false) }
                    if (it.progress > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(6.dp).background(Color(0x73000000))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(it.progress).background(Color.White))
                    }
                    if (f > 0f) Box(Modifier.fillMaxSize().border((4 * f).dp, Color.White.copy(alpha = .92f), RoundedCornerShape(14.dp)))
                }
            }
        }
        if (active) W.getOrNull(r)?.let {
            Column(Modifier.at(140f + r * 376f - off, if (head) 268f else 232f).widthIn(max = 640.dp)) {
                Txt(it.title, 28f, if (s.photo) Color.White else ink.ink, 500, s.homeFamily(), lineHeight = 36f, shadow = s.photo, translate = false)
                if (it.sub.isNotEmpty()) Txt(it.sub, 24f, (if (s.photo) Color.White else ink.ink).copy(alpha = .72f), 500, s.homeFamily(), lineHeight = 30f, shadow = s.photo, translate = false)
            }
        }
    }
}

/** Shelf: the focused app's first recommendation (or its soft TV banner) becomes the backdrop. Fast scrolling settles first. */
@Composable
private fun Hero(s: Shore, h: HomeScreen, bottom: Float = 380f) {
    val c = LocalContext.current; val id = s.visibleHome.getOrNull(h.i)
    val on = h.zone == "apps" || h.zone == "recs"
    val R = if (on) s.recsFor(id) else null; val pkg = if (on) s.app(id ?: "")?.takeIf { !it.input }?.pkg.orEmpty() else ""
    val item = R?.items?.getOrNull(if (h.zone == "recs") h.r else 0)
    val src = when { item != null && item.hero.isNotEmpty() -> item.hero; pkg.isNotEmpty() -> "/topshelf/banner/$pkg.jpg"; else -> "" }
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(src) {
        if (src.isEmpty()) { shown = null; return@LaunchedEffect }
        delay(160)
        shown = withContext(Dispatchers.IO) { Bitmaps.rec(c, s, src) }
    }
    Crossfade(shown, animationSpec = tween(600), label = "hero") { b ->
        if (b != null) Box(Modifier.fillMaxSize()) {
            Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xB306080A), .44f to Color(0x5706080A), .7f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x4D06080A), .45f to Color.Transparent, 1f to Color(0x9906080A))))
        }
    }
    val a = animated(if (item != null && shown != null) 1f else 0f, s, 300)
    if (item != null || a > 0f) Box(Modifier.at(140f, 0f).size(1180.dp, bottom.dp).alpha(if (s.idleHidden) 0f else a), contentAlignment = Alignment.BottomStart) {
        Column {
            Txt(item?.title ?: "", 72f, Color.White, 600, s.homeFamily(), -1.2f, 84f, shadow = true, translate = false)
            Txt(if (item?.watch?.isNotEmpty() == true) "Continue watching" else "Trending on " + (R?.service ?: ""), 32f, Color.White.copy(alpha = .82f), 500, s.homeFamily(), lineHeight = 40f, shadow = true, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Tile(s: Shore, a: AppEntry, m: DockMode, focus: Boolean, f: Float) {
    val c = LocalContext.current; val ink = s.ink
    val name = s.nameOf(a)
    if (s.shelf) {
        Column(Modifier.fillMaxSize().alpha(.84f + .16f * f).graphicsLayer { translationY = -3f * f * density; scaleX = 1 + .04f * f; scaleY = 1 + .04f * f },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            val banner = rememberBitmap("banner:${a.pkg}") { if (a.pkg.isNotEmpty()) Bitmaps.appIcon(c, "${a.pkg}.png", banner = true) else null }
            Box(Modifier.size(256.dp, 144.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x22FFFFFF)), contentAlignment = Alignment.Center) {
                if (banner != null) Image(banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else AppMark(s, a, 112.dp, 56.dp, ink.ink)
            }
            Box(Modifier.height(14.dp))
            Txt(name, when (s.v("tsize")) { "small" -> 26f; "large" -> 34f; else -> 30f }, ink.ink, s.textWeight(Fonts.role(s.v("font"), 1).weight), s.homeFamily(), -.3f, shadow = s.photo, translate = false)
        }
        return
    }
    // The web tile (style.css .tile .mark / .tile .label): fixed positions, not a centred column.
    val mode = s.v("apps")
    val markScale = when (s.v("isize")) { "small" -> .82f; "large" -> 1.22f; else -> 1f }
    val labelScale = when (s.v("tsize")) { "small" -> .86f; "large" -> 1.14f; else -> 1f }
    val rest = .84f + .16f * f
    Box(Modifier.fillMaxSize()) {
        if (mode != "text") {
            val icons = mode == "icons"
            val mw = if (icons) 136f else 120f; val mh = if (icons) 88f else 72f; val glyph = if (icons) 72f else 58f
            Box(Modifier.at((m.tw - mw) / 2, if (icons) 28f else 34f).alpha(rest).graphicsLayer {
                val k = markScale * (1 + .04f * f); scaleX = k; scaleY = k; translationY = -3f * f * density
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f)
            }) { AppMark(s, a, mw.dp, mh.dp, ink.ink, glyph = glyph.dp) }
        }
        if (mode != "icons") {
            val text = mode == "text"
            val base = if (text) 600 else Fonts.role(s.v("font"), 1).weight
            val weight = s.textWeight(base)
            val family = s.homeFamily()
            // dockLabelSize in main.js: one step smaller when the name is wider than the tile.
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val size = androidx.compose.runtime.remember(name, weight, family, text) {
                val full = if (text) 40f else 36f; val limit = if (text) 264f else 280f
                val w = measurer.measure(name, androidx.compose.ui.text.TextStyle(fontSize = full.sp, fontWeight = androidx.compose.ui.text.font.FontWeight(weight),
                    fontFamily = family, letterSpacing = (-.8f).sp), maxLines = 1, softWrap = false).size.width
                if (w > limit) (if (text) 34f else 32f) else full
            }
            val pad = if (text) 12f else 4f
            Box(Modifier.at(pad, if (text) 28f else 128f).width((m.tw - 2 * pad).dp).alpha(rest).graphicsLayer {
                scaleX = labelScale; scaleY = labelScale; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 0f)
            }, contentAlignment = Alignment.TopCenter) {
                Txt(name, size, ink.ink, weight, family, -.8f, if (text) 48f else 44f, shadow = s.photo, translate = false,
                    align = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun InputRow(s: Shore, h: HomeScreen, preview: Boolean) {
    // As renderInputRow() in main.js: the Home controls' style with the input icon, just above the Dock's left edge.
    val (x, y, _) = dockBox(s, s.visibleHome.size, s.shelfLifted && !preview)
    Box(Modifier.at(x + 2f, y - 84f)) {
        UtilButtons(s, s.inputRow.mapNotNull { id -> s.app(id)?.let { "input" to s.nameOf(it) } }, if (!preview && h.zone == "inputs") h.ii else -1, false)
    }
}

/** List: big names, five full rows, faded at both ends; Glass focus is a material plate behind the name. */
@Composable
private fun ListApps(s: Shore, h: HomeScreen, preview: Boolean) {
    val c = LocalContext.current; val ink = s.ink; val apps = s.visibleHome; val w = s.wallOf()
    val glass = s.v("focus") == "glass"; val mode = s.v("apps")
    val pitch = 128f; val firstTop = 148f
    val sel = h.i.coerceIn(0, (apps.size - 1).coerceAtLeast(0))
    // As scroll.photo in main.js: the window stays put while focus is between its 2nd and 4th row.
    val first = h.listFirst.coerceIn(sel - 3, (sel - 1).coerceAtLeast(0)).coerceIn(0, (apps.size - 5).coerceAtLeast(0))
    if (first != h.listFirst) androidx.compose.runtime.SideEffect { h.listFirst = first }
    val off = animated(first * pitch, s)
    val layer = rememberBitmap("L" + w.id + s.v("material")) { if (s.photo && glass) Bitmaps.asset(c, Catalog.material(w, s.v("material")), 2) else null }
    val base = when (s.v("tsize")) { "small" -> 72f; "large" -> 100f; else -> 88f }
    val weight = s.textWeight(Fonts.role(s.v("font"), 0).weight); val family = s.homeFamily()
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    fun widthOf(name: String, size: Float) = measurer.measure(name, androidx.compose.ui.text.TextStyle(fontSize = size.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight(weight), fontFamily = family, letterSpacing = (-1.8f).sp), maxLines = 1, softWrap = false).size.width.toFloat()
    Box(Modifier.at(112f, 72f).size(1200.dp, 944.dp).fadeEdges(true, true, 164.dp, false, 0f)) {
        apps.forEachIndexed { n, id ->
            val a = s.app(id) ?: return@forEachIndexed
            val focus = !preview && h.zone == "apps" && n == sel
            val f = animated(if (focus) 1f else 0f, s, 160)
            val rest = if (glass) .84f else .62f
            val name = s.nameOf(a)
            // photoLabel(): 88 px, 76 when the name is wider than 992.
            val size = androidx.compose.runtime.remember(name, base, weight, family) { if (base == 88f && widthOf(name, 88f) > 992f) 76f else base }
            val plateW = when (mode) {
                "icons" -> 144f
                "text" -> (minOf(widthOf(name, size), 992f) + 84f).coerceIn(280f, 1076f)
                else -> (minOf(widthOf(name, size), 992f) + 184f).coerceIn(360f, 1176f)
            }
            Box(Modifier.at(0f, firstTop + n * pitch - off).size(plateW.dp, 134.dp)
                .then(if (glass && f > 0) (if (s.photo) Modifier.glass(layer, 38.dp, Color(if (w.light) 0x330C0A08 else 0x1F0C0A08)) else Modifier.plate(f, ink, false, 38.dp)) else Modifier)) {
                Box(Modifier.fillMaxSize().alpha(rest + (1 - rest) * f)
                    .graphicsLayer { if (!glass) { val k = 1 + .05f * f; scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(28f / plateW, .5f) } }) {
                    if (mode != "text") Box(Modifier.at(28f, if (mode == "icons") 20f else 32f)) {
                        if (mode == "icons") AppMark(s, a, 88.dp, 88.dp, ink.ink, glyph = 72.dp) else AppMark(s, a, 84.dp, 64.dp, ink.ink, glyph = 54.dp)
                    }
                    if (mode != "icons") Box(Modifier.at(if (mode == "text") 28f else 128f, if (size == 76f) 10.36f else 9.68f)) {
                        Txt(name, size, ink.ink, weight, family, -1.8f, size * 1.18f, Modifier.widthIn(max = 992.dp), shadow = s.photo, translate = false)
                    }
                }
            }
        }
    }
    // Icons only: the focused app's name beside its row (.l-list .app-focus-name, 40 px at x 280).
    if (mode == "icons" && h.zone == "apps" && !preview) apps.getOrNull(sel)?.let { id ->
        Box(Modifier.at(280f, 72f + firstTop + (sel - first) * pitch + 67f - 24f)) {
            Txt(s.app(id)?.let { s.nameOf(it) } ?: "", 40f, ink.ink, weight, family, -.6f, 48f, Modifier.widthIn(max = 1056.dp), shadow = s.photo, translate = false)
        }
    }
}
