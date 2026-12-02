package app.cleanframe.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

// ---------------------------------------------------------------- shared pieces

/** A sheet: Home hidden behind the matte panel, a title at the top left. */
@Composable
fun Sheet(s: Shore, title: String, crumb: String = "", content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        SheetGround(s)
        if (crumb.isNotEmpty()) Row(Modifier.at(140f, 68f), verticalAlignment = Alignment.CenterVertically) {
            Icon("left", s.ink.mute, 24.dp, 2f); Box(Modifier.width(8.dp)); Txt(crumb, 28f, s.ink.mute, 500, spacing = -.2f)
        }
        Box(Modifier.at(140f, if (crumb.isEmpty()) 72f else 132f)) { Txt(title, 56f, s.ink.ink, 500, spacing = -1.6f, lineHeight = 68f) }
        content()
        s.note?.let { Box(Modifier.at(1100f, 968f)) { Txt(it, 26f, s.ink.mute, maxLines = 2, modifier = Modifier.width(700.dp)) } }
        s.error?.let { Box(Modifier.at(1100f, 968f)) { Txt(it, 26f, s.ink.warn, maxLines = 2, modifier = Modifier.width(700.dp)) } }
    }
}

/** Focus: a solid plate under the row, the text inverted. */
@Composable
fun FocusRow(s: Shore, focus: Boolean, modifier: Modifier = Modifier, radius: Float = 20f, dim: Boolean = false, content: @Composable (Color, Color) -> Unit) {
    val ink = s.ink; val f = animated(if (focus) 1f else 0f, s, 140)
    Box(modifier.clip(RoundedCornerShape(radius.dp)).background(if (f > 0f) ink.solid.copy(alpha = f) else Color.Transparent).alpha(if (dim) .45f else 1f)) {
        content(if (f > .5f) ink.solidInk else ink.ink, if (f > .5f) ink.solidMute else ink.mute)
    }
}

/** A row choice in a Settings page. */
class Item(
    val label: String, val desc: String = "", val tick: Boolean = false, val applied: Boolean = false, val disabled: Boolean = false,
    val more: Boolean = false, val app: AppEntry? = null, val thumb: Wall? = null, val mark: String? = null, val act: (Shore) -> Unit = {},
    /** One of several in a list (a check on the right) rather than an on/off switch. */
    val radio: Boolean = false,
)

class Section(val title: String, val items: List<Item>, val horizontal: Boolean = false, val reason: String = "")

fun choice(s: Shore, axis: String, value: String, disabled: Boolean = false, label: String? = null, desc: String = "", act: ((Shore) -> Unit)? = null): Item {
    val toggle = axis in Axes.TOGGLES
    val applied = s.v(axis) == value
    return Item(label ?: Axes.valueName(axis, value), desc, tick = true, applied = applied, disabled = disabled, radio = !toggle,
        act = act ?: { if (toggle) it.toggle(axis) else it.set(axis, value) })
}

fun options(s: Shore, axis: String, values: List<String>, disabled: Boolean = false) = values.map { choice(s, axis, it, disabled) }

@Composable
fun Tick(s: Shore, on: Boolean, color: Color) {
    Box(Modifier.size(32.dp).border(1.6.dp, color.copy(alpha = if (on) 1f else .5f), CircleShape).background(if (on) color else Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center) { if (on) Icon("check", if (color == s.ink.solidInk) s.ink.solid else s.ink.ground, 22.dp, 2.4f) }
}

/** Sections of rows, scrolled so the focused row stays in view. Horizontal sections are one row of chips (style.css .setting-*). */
class Pager {
    var r by mutableIntStateOf(0)
    var c by mutableIntStateOf(0)

    fun rows(sections: List<Section>): List<List<Item>> = sections.flatMap { if (it.horizontal) listOf(it.items) else it.items.map { i -> listOf(i) } }.filter { it.isNotEmpty() }

    /** The row focus really sits on: disabled rows are passed over, as in the web's detailRows. */
    fun at(rows: List<List<Item>>): Int {
        val want = r.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
        return (want until rows.size).firstOrNull { live(rows[it]) } ?: (want downTo 0).firstOrNull { live(rows[it]) } ?: want
    }
    private fun live(row: List<Item>) = row.any { !it.disabled }

    /** Moves focus or runs the focused choice; returns false for keys it leaves to the caller. */
    fun key(s: Shore, sections: List<Section>, k: String): Boolean {
        val rows = rows(sections); if (rows.isEmpty()) return false
        r = at(rows); c = c.coerceIn(0, rows[r].size - 1)
        when (k) {
            "up" -> ((r - 1) downTo 0).firstOrNull { live(rows[it]) }?.let { r = it; c = c.coerceAtMost(rows[r].size - 1) }
            "down" -> ((r + 1) until rows.size).firstOrNull { live(rows[it]) }?.let { r = it; c = c.coerceAtMost(rows[r].size - 1) }
            "left" -> ((c - 1) downTo 0).firstOrNull { !rows[r][it].disabled }?.let { c = it } ?: return false
            "right" -> ((c + 1) until rows[r].size).firstOrNull { !rows[r][it].disabled }?.let { c = it } ?: return false
            "ok" -> { val it = rows[r][c]; if (!it.disabled) it.act(s) }
            else -> return false
        }
        return true
    }

    private fun lineHeight(it: Item) = if (it.desc.isNotEmpty()) 120f else 78f

    @Composable
    fun Draw(s: Shore, sections: List<Section>, x: Float, y: Float, w: Float, h: Float) {
        val ink = s.ink; var row = 0; var top = 0f; var focusTop = 0f; val fr = at(rows(sections))
        // Measure first: where the focused row sits, so the column can slide it into view.
        sections.forEachIndexed { n, sec ->
            if (n > 0) top += 32f
            if (sec.title.isNotEmpty()) top += 48f
            if (sec.horizontal) { if (row == fr) focusTop = top; top += 92f; row++ }
            else sec.items.forEach { if (row == fr) focusTop = top; top += lineHeight(it) + 4f; row++ }
            if (sec.reason.isNotEmpty()) top += 16f + 36f * ((sec.reason.length / 44) + 1).coerceAtMost(3)
        }
        val shift = animated((focusTop - h * .45f).coerceIn(0f, (top - h).coerceAtLeast(0f)), s, 220)
        row = 0
        Box(Modifier.at(x, y).size(w.dp, h.dp).clip(RoundedCornerShape(0.dp)).fadeEdges(shift > 1f, top - shift > h + 1f, 96.dp, false, 0f)) {
            Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset(y = (-shift).dp).width(w.dp)) {
                sections.forEachIndexed { n, sec ->
                    if (n > 0) Box(Modifier.height(32.dp))
                    if (sec.title.isNotEmpty()) Box(Modifier.height(48.dp)) { Txt(sec.title, 28f, ink.mute, 500, spacing = -.2f) }
                    if (sec.horizontal) { Chips(s, sec, row == fr, w); Box(Modifier.height(8.dp)); row++ } else sec.items.forEach { it -> Line(s, it, row == fr, w); row++ }
                    if (sec.reason.isNotEmpty()) Txt(sec.reason, 26f, ink.mute, 500, lineHeight = 36f, maxLines = 3, modifier = Modifier.padding(top = 16.dp).width(w.dp))
                }
            }
        }
    }

    /** Options in one row: a quiet track, the chosen option filled, focus solid. */
    @Composable
    private fun Chips(s: Shore, sec: Section, mine: Boolean, w: Float) {
        val ink = s.ink; val n = sec.items.size
        val size = when { n >= 5 -> 27f; n == 4 -> 30f; else -> 33f }
        Row(Modifier.width(w.dp).height(84.dp).background(ink.ink.copy(alpha = .06f), RoundedCornerShape(24.dp)).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            sec.items.forEachIndexed { j, it ->
                val focus = mine && c == j
                val chosen = animated(if (it.applied) 1f else 0f, s, 180)
                FocusRow(s, focus, Modifier.weight(1f).fillMaxHeight(), 18f) { fg, mute ->
                    Box(Modifier.fillMaxSize().background(if (!focus && chosen > 0f) ink.ink.copy(alpha = .14f * chosen) else Color.Transparent, RoundedCornerShape(18.dp))
                        .padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        val color = when { it.disabled -> if (focus) mute else ink.faint; focus || it.applied -> fg; else -> mute }
                        Txt(it.label, size, color, if (it.applied) 600 else 500, spacing = -.4f, fit = true)
                    }
                }
            }
        }
    }

    @Composable
    private fun Line(s: Shore, it: Item, focus: Boolean, w: Float) {
        val hgt = lineHeight(it)
        FocusRow(s, focus, Modifier.padding(bottom = 4.dp).size(w.dp, hgt.dp), 20f) { fg, mute ->
            val color = if (it.disabled) (if (focus) mute else s.ink.faint) else fg
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    it.thumb != null -> { Photo(Catalog.image(s.ctx, it.thumb.thumb), Modifier.size(80.dp, 50.dp).clip(RoundedCornerShape(10.dp)), 0); Box(Modifier.width(20.dp)) }
                    it.app != null -> { Box(Modifier.size(56.dp, 40.dp), contentAlignment = Alignment.Center) { AppMark(s, it.app, 56.dp, 40.dp, color) }; Box(Modifier.width(20.dp)) }
                    it.mark != null -> { MarkIcon(it.mark, color, 56.dp, 40.dp); Box(Modifier.width(20.dp)) }
                }
                Column(Modifier.weight(1f)) {
                    Txt(it.label, 36f, color, 500, spacing = -.5f, fit = true)
                    if (it.desc.isNotEmpty()) Txt(it.desc, 25f, mute, 400, lineHeight = 34f, fit = true)
                }
                Box(Modifier.width(16.dp))
                when {
                    it.tick && it.radio -> Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { if (it.applied) Icon("check", color, 30.dp, 2.4f) }
                    it.tick -> Switch(s, it.applied, focus, it.disabled)
                    !it.disabled -> Icon("right", if (focus) fg else mute, 28.dp, 2f)
                }
            }
        }
    }
}

/** An on/off switch: a pill with a sliding knob, filled when on. */
@Composable
fun Switch(s: Shore, on: Boolean, focus: Boolean, disabled: Boolean = false) {
    val ink = s.ink; val k = animated(if (on) 1f else 0f, s, 180)
    val track = if (focus) ink.solidInk else ink.ink
    val knob = if (focus) ink.solid else ink.ground
    Box(Modifier.size(64.dp, 38.dp).alpha(if (disabled) .4f else 1f).clip(RoundedCornerShape(19.dp))
        .background(track.copy(alpha = .22f + .78f * k)).border(1.5.dp, track.copy(alpha = .5f * (1 - k)), RoundedCornerShape(19.dp))) {
        Box(Modifier.offset(x = (5 + 26 * k).dp, y = 5.dp).size(28.dp).background(if (k > .5f) knob else track.copy(alpha = .9f), CircleShape))
    }
}

// ---------------------------------------------------------------- messages and PIN

/** A short question over Home (or over a sheet): choices in a row, Back cancels. */
class MessageScreen(val title: String, val body: String, val choices: List<Pair<String, (Shore) -> Unit>>) : Screen() {
    override val sheet = false
    var i by mutableIntStateOf(0)
    override fun key(s: Shore, k: String) {
        when (k) {
            "left" -> if (i > 0) i--
            "right" -> if (i < choices.size - 1) i++
            "back" -> s.pop()
            "ok" -> { s.pop(); choices[i].second(s) }
        }
    }

    @Composable override fun Draw(s: Shore) {
        val ink = Ink.Dark
        Box(Modifier.fillMaxSize().background(Color(0xB3080A0C)), contentAlignment = Alignment.Center) {
            Column(Modifier.width(1040.dp).background(Color(0xF0181B1E), RoundedCornerShape(36.dp)).padding(56.dp)) {
                Txt(title, 48f, ink.ink, 500, s.homeFamily(), maxLines = 2)
                if (body.isNotEmpty()) Txt(body, 30f, ink.mute, 500, lineHeight = 42f, maxLines = 4, modifier = Modifier.padding(top = 16.dp))
                Row(Modifier.padding(top = 40.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    choices.forEachIndexed { n, (label, _) ->
                        val f = n == i
                        Box(Modifier.height(80.dp).background(if (f) ink.solid else ink.plate, RoundedCornerShape(20.dp)).padding(horizontal = 36.dp), contentAlignment = Alignment.Center) {
                            Txt(label, 32f, if (f) ink.solidInk else ink.ink, 500)
                        }
                    }
                }
            }
        }
    }

    companion object {
        /** Back on Home: Shore is the Home app, so leaving means the TV's own Home. */
        fun leave() = MessageScreen("Leave Home?", T("Open") + " " + T("Google TV Home") + "?", listOf(
            "Stay" to { _: Shore -> }, "Google TV Home" to { s: Shore -> s.bridge.systemHome() }))
    }
}

/** Four digits on a keypad: the PIN guards Settings and locked apps. */
/** What's new in this version: the release's notes, at most six, then OK. */
class WhatsNewScreen(val version: String, val title: String, val items: List<String>) : Screen() {
    override fun key(s: Shore, k: String) { if (k == "ok" || k == "back") s.pop() }
    @Composable override fun Draw(s: Shore) {
        val ink = s.ink
        Box(Modifier.fillMaxSize()) {
            SheetGround(s)
            Box(Modifier.at(140f, 120f)) { Txt(T("What’s new in Shore") + " " + version, 30f, ink.mute, 600, translate = false) }
            Box(Modifier.at(140f, 168f).widthIn(max = 1640.dp)) { Txt(title, 64f, ink.ink, 500, spacing = -1.8f, lineHeight = 76f, translate = false) }
            Column(Modifier.at(140f, 300f).width(1560.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                (items.take(6) + if (items.size > 6) listOf(T("And ${items.size - 6} more")) else emptyList()).forEachIndexed { n, it ->
                    Row {
                        if (n < 6) Box(Modifier.padding(start = 4.dp, top = 15.dp, end = 22.dp).size(10.dp).background(ink.ink.copy(alpha = .55f), RoundedCornerShape(5.dp)))
                        else Box(Modifier.width(36.dp))
                        Txt(it, 30f, if (n < 6) ink.ink else ink.mute, 500, lineHeight = 40f, maxLines = 2, translate = false)
                    }
                }
            }
            Box(Modifier.at(140f, 904f).height(80.dp).background(ink.solid, RoundedCornerShape(20.dp)).padding(horizontal = 48.dp), contentAlignment = Alignment.Center) {
                Txt("OK", 32f, ink.solidInk, 500)
            }
        }
    }
}

class PinScreen(val what: String, val then: () -> Unit) : Screen() {
    var digits by mutableStateOf("")
    var i by mutableIntStateOf(0)
    var wrong by mutableStateOf(false)
    private val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "del", "0", "back")

    fun focusDigit(): String? = keys[i].takeIf { it.length == 1 }
    fun focusDel() = keys[i] == "del"
    fun move(k: String) {
        when (k) {
            "left" -> if (i % 3 > 0) i--
            "right" -> if (i % 3 < 2) i++
            "up" -> if (i >= 3) i -= 3
            "down" -> if (i < 9) i += 3
        }
    }

    override fun key(s: Shore, k: String) {
        if (k.startsWith("char:")) { k.removePrefix("char:").takeIf { it.length == 1 && it[0].isDigit() }?.let { press(s, it) }; return }
        when (k) {
            "back" -> s.pop()
            "ok" -> when (keys[i]) { "del" -> digits = digits.dropLast(1); "back" -> s.pop(); else -> press(s, keys[i]) }
            else -> move(k)
        }
    }

    private fun press(s: Shore, d: String) {
        wrong = false; digits += d
        if (digits.length < 4) return
        if (Shore.pinHash(digits) == s.lock.pin) { s.pop(); then() } else { wrong = true; digits = "" }
    }

    @Composable override fun Draw(s: Shore) = Body(s, "Enter the PIN", T(if (wrong) "Wrong PIN" else what))

    @Composable fun Body(s: Shore, title: String, line: String) = Sheet(s, title) {
        val ink = s.ink
        Box(Modifier.at(112f, 150f)) { Txt(line, 30f, if (wrong) ink.warn else ink.mute, translate = false) }
        Row(Modifier.at(112f, 240f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            repeat(4) { n -> Box(Modifier.size(28.dp).border(2.dp, ink.ink, CircleShape).background(if (n < digits.length) ink.ink else Color.Transparent, CircleShape)) }
        }
        Column(Modifier.at(112f, 320f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            keys.chunked(3).forEachIndexed { row, three ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    three.forEachIndexed { col, key ->
                        FocusRow(s, i == row * 3 + col, Modifier.size(144.dp, 120.dp)) { fg, _ ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                when (key) { "del" -> Icon("delete", fg, 40.dp); "back" -> Icon("back", fg, 40.dp); else -> Txt(key, 48f, fg, 400, translate = false) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- All apps

/** Every installed app and the inputs, five to a row. OK opens; Long OK adds to or removes from Home. */
class AllAppsScreen : Screen() {
    var i by mutableIntStateOf(0)
    var zone by mutableStateOf("grid")   // head (Search, Apps on Home) or grid
    var h by mutableIntStateOf(0)
    var top by mutableIntStateOf(0)      // the first of three visible rows (t.top in main.js)
    fun list(s: Shore) = (s.installed + s.inputs).sortedBy { s.nameOf(it).lowercase() }

    override fun key(s: Shore, k: String) {
        val l = list(s)
        if (k.startsWith("char:")) { s.push(SearchScreen(k.removePrefix("char:"))); return }
        if (zone == "head" || l.isEmpty()) {
            when (k) {
                "left" -> if (h > 0) h--
                "right" -> if (h < 1) h++
                "down" -> if (l.isNotEmpty()) zone = "grid"
                "ok" -> if (h == 0) s.push(SearchScreen()) else s.push(EditorScreen())
                "back" -> s.pop()
            }
            if (l.isEmpty() && k == "up") zone = "head"
            return
        }
        when (k) {
            "left" -> if (i % 5 > 0) i--
            "right" -> if (i % 5 < 4 && i < l.size - 1) i++
            "up" -> if (i >= 5) i -= 5 else { zone = "head"; h = 0 }
            "down" -> if (i + 5 < l.size) i += 5 else if (i / 5 < (l.size - 1) / 5) i = l.size - 1
            "ok" -> s.launch(l[i].id)
            "hold" -> { val a = l[i]; if (a.id in s.home) { if (s.homeRemove(a.id)) s.note = "${s.nameOf(a)} is off Home." } else if (s.homeAdd(a.id)) s.note = "${s.nameOf(a)} is on Home." }
            "back" -> s.pop()
        }
        val row = i / 5; val rows = (l.size + 4) / 5
        if (row < top) top = row; if (row > top + 2) top = row - 2
        top = top.coerceIn(0, (rows - 3).coerceAtLeast(0))
    }

    /** As the apps sheet in main.js: 320×216 tiles on a 344×240 grid, three rows in view, a glass plate on focus. */
    @Composable override fun Draw(s: Shore) = Sheet(s, "All apps") {
        val l = list(s); val ink = s.ink
        HeadButtons(s, listOf("search" to "Search", "home" to "Apps on Home"), if (zone == "head") h else -1)
        if (l.isEmpty()) { Box(Modifier.at(140f, 148f)) { Txt(if (s.catalogError) "Could not read installed apps." else "Loading installed apps…", 30f, ink.mute, 500, spacing = -.2f) }; return@Sheet }
        val rows = (l.size + 4) / 5
        val shift = animated(top * 240f, s, 220)
        Box(Modifier.at(112f, 232f).size(1696.dp, 720.dp).clip(RoundedCornerShape(0.dp))) {
            l.forEachIndexed { n, a ->
                val x = (n % 5) * 344f; val y = (n / 5) * 240f - shift
                if (y > -240f && y < 720f) Box(Modifier.at(x, y).size(320.dp, 216.dp).plate(animated(if (zone == "grid" && n == i) 1f else 0f, s, 140), ink, s.photo, 32.dp)) {
                    val f = if (zone == "grid" && n == i) 1f else 0f
                    Box(Modifier.at(100f, 30f).alpha(.88f + .12f * f).graphicsLayer { translationY = -3f * f * density; scaleX = 1 + .04f * f; scaleY = 1 + .04f * f }) {
                        AppMark(s, a, 120.dp, 72.dp, ink.ink, glyph = 58.dp)
                    }
                    Box(Modifier.at(12f, 114f).width(296.dp), contentAlignment = Alignment.TopCenter) {
                        Txt(s.nameOf(a), 34f, ink.ink, 500, spacing = -.6f, lineHeight = 44f, translate = false)
                    }
                    if (a.id in s.home) Row(Modifier.at(8f, 164f).size(304.dp, 36.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        val c = if (f > 0f) ink.ink else ink.mute
                        Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c), contentAlignment = Alignment.Center) { Icon("check", ink.ground, 18.dp, 2.4f) }
                        Txt("On Home", 28f, c, 500, lineHeight = 36f)
                    }
                }
            }
        }
        if (top > 0) Box(Modifier.at(940f, 192f)) { Icon("up", ink.mute, 40.dp, 1.8f) }
        if (rows - top > 3) Box(Modifier.at(940f, 976f)) { Icon("down", ink.mute, 40.dp, 1.8f) }
    }
}

/** The buttons at the top right of a sheet (.s-head .btn): icon and label, solid when focused. */
@Composable
fun HeadButtons(s: Shore, list: List<Pair<String, String>>, focus: Int) {
    val ink = s.ink
    Box(Modifier.at(0f, 72f).width(1808.dp), contentAlignment = Alignment.TopEnd) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            list.forEachIndexed { n, (icon, label) ->
                val on = n == focus
                Row(Modifier.height(64.dp).background(if (on) ink.solid else Color.Transparent, RoundedCornerShape(32.dp)).padding(start = 24.dp, end = 30.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val c = if (on) ink.solidInk else if (focus >= 0) ink.mute else ink.faint
                    if (icon.isNotEmpty()) Icon(icon, c, 30.dp, 1.6f); Txt(label, 30f, c, 500, spacing = -.3f)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Search

/** Type on the remote, a keyboard or the phone. Up to eight results; the six-column keyboard underneath. */
class SearchScreen(start: String = "") : Screen() {
    var q by mutableStateOf(start)
    var zone by mutableStateOf("keys") // keys, results
    var i by mutableIntStateOf(0)
    var r by mutableIntStateOf(0)
    private val keys = ("abcdefghijklmnopqrstuvwxyz1234567890".map { it.toString() }) + listOf("space", "delete")

    fun results(s: Shore): List<AppEntry> {
        val t = q.trim().lowercase(); if (t.isEmpty()) return emptyList()
        val all = (s.installed + s.inputs).distinctBy { it.id }
        return (all.filter { s.nameOf(it).lowercase().startsWith(t) } + all.filter { s.nameOf(it).lowercase().contains(t) }).distinctBy { it.id }.take(8)
    }

    fun type(text: String, enter: Boolean, s: Shore) { q += text; if (enter) results(s).firstOrNull()?.let { s.launch(it.id) } }

    override fun key(s: Shore, k: String) {
        if (k.startsWith("char:")) { val ch = k.removePrefix("char:"); if (ch == "\b") q = q.dropLast(1) else q += ch; return }
        val res = results(s)
        if (zone == "results") {
            r = r.coerceIn(0, (res.size - 1).coerceAtLeast(0))
            when (k) {
                "up" -> if (r > 0) r--
                "down" -> if (r < res.size - 1) r++
                "left", "back" -> zone = "keys"
                "ok" -> res.getOrNull(r)?.let { s.launch(it.id) }
            }
            return
        }
        when (k) {
            "left" -> if (i % 6 > 0) i--
            "right" -> if (i % 6 < 5 && i < keys.size - 1) i++ else if (res.isNotEmpty()) { zone = "results"; r = 0 }
            "up" -> if (i >= 6) i -= 6
            "down" -> if (i + 6 < keys.size) i += 6
            "ok" -> when (keys[i]) { "space" -> q += " "; "delete" -> q = q.dropLast(1); else -> q += keys[i] }
            "back" -> if (q.isNotEmpty()) q = q.dropLast(1) else s.pop()
        }
    }

    @Composable override fun Draw(s: Shore) = Sheet(s, "Search") {
        val ink = s.ink; val res = results(s)
        Box(Modifier.at(112f, 170f).size(760.dp, 88.dp).background(ink.plate, RoundedCornerShape(20.dp)).padding(horizontal = 28.dp), contentAlignment = Alignment.CenterStart) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon("search", ink.mute, 32.dp); Box(Modifier.width(16.dp))
                Txt(if (q.isEmpty()) "Type a name" else q + "▏", 36f, if (q.isEmpty()) ink.faint else ink.ink, 500, translate = q.isEmpty())
            }
        }
        Column(Modifier.at(112f, 290f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.chunked(6).forEachIndexed { row, six ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    six.forEachIndexed { col, key ->
                        val w = if (key.length > 1) 248f else 120f
                        FocusRow(s, zone == "keys" && i == row * 6 + col, Modifier.size(w.dp, 88.dp).background(ink.plate, RoundedCornerShape(20.dp))) { fg, _ ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                when (key) { "space" -> Icon("space", fg, 40.dp); "delete" -> Icon("delete", fg, 36.dp); else -> Txt(key.uppercase(), 34f, fg, 500, translate = false) }
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.at(1000f, 170f).width(808.dp)) {
            if (q.isNotBlank() && res.isEmpty()) Txt("No app called “$q”.", 30f, ink.mute, translate = false)
            res.forEachIndexed { n, a ->
                FocusRow(s, zone == "results" && n == r, Modifier.size(808.dp, 96.dp).padding(bottom = 8.dp)) { fg, mute ->
                    Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(72.dp, 48.dp), contentAlignment = Alignment.Center) { AppMark(s, a, 72.dp, 48.dp, fg) }
                        Box(Modifier.width(20.dp)); Txt(s.nameOf(a), 34f, fg, 500, translate = false)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Apps on Home

/** The editor: Home's apps on the left (OK lifts one to move it, Remove takes it off), everything else on the right. */
class EditorScreen : Screen() {
    var zone by mutableStateOf("home") // head, home, other
    var h by mutableIntStateOf(0)      // head: 0 undo, 1 done
    var i by mutableIntStateOf(0)
    var j by mutableIntStateOf(0)
    var part by mutableStateOf("name") // name, remove
    var lifted by mutableStateOf<List<String>?>(null)
    var liftedFrom = 0
    private var undo: List<String>? = null

    fun other(s: Shore): List<String> {
        val all = (s.installed + s.inputs).map { it.id }.filter { it !in s.home }
        val recent = s.recent.filter { it in all }
        return recent + all.filter { it !in recent }.sortedBy { s.app(it)?.let(s::nameOf)?.lowercase() ?: it }
    }

    override fun key(s: Shore, k: String) {
        val H = lifted ?: s.home; val O = other(s)
        lifted?.let { L ->
            val d = if (k == "up") -1 else if (k == "down") 1 else 0
            if (d != 0 && i + d in L.indices) { lifted = L.toMutableList().also { val t = it[i + d]; it[i + d] = it[i]; it[i] = t }; i += d }
            else if (k == "ok") { if (L != s.home) { undo = s.home; if (s.homeMove(L)) s.note = "${name(s, L[i])} moved to position ${i + 1}." }; lifted = null }
            else if (k == "back") { i = liftedFrom; lifted = null }
            return
        }
        if (k == "back") { s.pop(); return }
        when (zone) {
            "head" -> when (k) {
                "left" -> if (h > 0) h--
                "right" -> if (h < 1) h++
                "down" -> zone = "home"
                "ok" -> if (h == 0) undo?.let { if (s.homeMove(it)) { undo = null; s.note = null } } else s.pop()
            }
            "home" -> when (k) {
                "up" -> if (i > 0) i-- else zone = "head"
                "down" -> if (i < H.size - 1) i++
                "right" -> if (part == "name") part = "remove" else if (O.isNotEmpty()) { zone = "other"; j = j.coerceIn(0, O.size - 1) }
                "left" -> if (part == "remove") part = "name"
                "ok" -> if (part == "name") { lifted = H; liftedFrom = i } else H.getOrNull(i)?.let { id ->
                    undo = s.home
                    if (s.homeRemove(id)) { zone = "other"; j = other(s).indexOf(id).coerceAtLeast(0); i = i.coerceAtMost(s.home.size - 1); s.note = "${name(s, id)} is in Recently removed. OK puts it back." }
                }
            }
            else -> when (k) {
                "up" -> if (j > 0) j-- else zone = "head"
                "down" -> if (j < O.size - 1) j++
                "left" -> if (H.isNotEmpty()) { zone = "home"; part = "name"; i = i.coerceIn(0, H.size - 1) }
                "ok" -> O.getOrNull(j)?.let { id ->
                    undo = s.home
                    if (s.homeAdd(id)) { zone = "home"; i = s.home.indexOf(id); part = "remove"; j = j.coerceAtMost((other(s).size - 1).coerceAtLeast(0)); s.note = "${name(s, id)} is on Home, position ${i + 1}." }
                }
            }
        }
    }

    private fun name(s: Shore, id: String) = s.app(id)?.let(s::nameOf) ?: id

    @Composable override fun Draw(s: Shore) = Sheet(s, "Apps on Home") {
        val ink = s.ink; val H = lifted ?: s.home; val O = other(s)
        Row(Modifier.at(1300f, 72f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("Undo", "Done").forEachIndexed { n, l ->
                FocusRow(s, zone == "head" && h == n && lifted == null, Modifier.height(72.dp), dim = n == 0 && undo == null) { fg, _ ->
                    Box(Modifier.height(72.dp).padding(horizontal = 32.dp), contentAlignment = Alignment.Center) { Txt(l, 30f, fg) }
                }
            }
        }
        Box(Modifier.at(112f, 200f)) { Txt("On Home · ${H.size} of ${Shore.CAP}", 26f, ink.mute, translate = false) }
        Column(Modifier.at(112f, 264f)) {
            H.forEachIndexed { n, id ->
                val a = s.app(id); val focus = zone == "home" && n == i; val up = lifted != null && n == i
                Row(Modifier.height(80.dp), verticalAlignment = Alignment.CenterVertically) {
                    FocusRow(s, focus && (part == "name" || up), Modifier.size(700.dp, 72.dp).graphicsLayer { if (up) { scaleX = 1.02f; scaleY = 1.02f } }) { fg, mute ->
                        Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt("${n + 1}", 26f, mute, 500, modifier = Modifier.width(44.dp), translate = false)
                            if (a != null) Box(Modifier.size(56.dp, 40.dp), contentAlignment = Alignment.Center) { AppMark(s, a, 56.dp, 40.dp, fg) }
                            Box(Modifier.width(16.dp)); Txt(name(s, id), 30f, fg, 500, translate = false, modifier = Modifier.weight(1f))
                            if (up) { Icon("up", fg, 26.dp); Icon("down", fg, 26.dp) }
                        }
                    }
                    Box(Modifier.width(12.dp))
                    if (lifted == null) FocusRow(s, focus && part == "remove", Modifier.size(160.dp, 72.dp)) { fg, _ ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Txt("Remove", 26f, fg) }
                    }
                }
            }
        }
        Box(Modifier.at(1040f, 200f)) { Txt(if (s.recent.isNotEmpty()) "Recently removed" else "Other installed apps", 26f, ink.mute) }
        val shift = animated(((j - 6).coerceAtLeast(0) * 80f), s, 200)
        Box(Modifier.at(1040f, 264f).size(768.dp, 690.dp).clip(RoundedCornerShape(0.dp))) {
            Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset(y = (-shift).dp)) {
                O.forEachIndexed { n, id ->
                    val a = s.app(id)
                    FocusRow(s, zone == "other" && n == j && lifted == null, Modifier.size(768.dp, 72.dp)) { fg, _ ->
                        Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (a != null) Box(Modifier.size(56.dp, 40.dp), contentAlignment = Alignment.Center) { AppMark(s, a, 56.dp, 40.dp, fg) }
                            Box(Modifier.width(16.dp)); Txt(name(s, id), 30f, fg, 500, translate = false, modifier = Modifier.weight(1f))
                            Icon("plus", fg, 28.dp)
                        }
                    }
                    Box(Modifier.height(8.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Wallpaper gallery

/** Every photo Shore has, five to a row. OK makes it the wallpaper; Long OK marks it a favourite for rotation. */
class GalleryScreen(val pick: ((Shore, Wall) -> Unit)? = null) : Screen() {
    var i by mutableIntStateOf(-1)
    fun list(s: Shore) = s.walls.filter { it.id !in s.hide }

    override fun key(s: Shore, k: String) {
        val l = list(s); if (i < 0) i = l.indexOfFirst { it.id == s.wall }.coerceAtLeast(0)
        when (k) {
            "left" -> if (i % 5 > 0) i--
            "right" -> if (i % 5 < 4 && i < l.size - 1) i++
            "up" -> if (i >= 5) i -= 5
            "down" -> if (i + 5 < l.size) i += 5
            "ok" -> l.getOrNull(i)?.let { w -> if (pick != null) pick.invoke(s, w) else s.pickWall(w.id); s.pop() }
            "hold" -> l.getOrNull(i)?.let { w -> s.fav = if (w.id in s.fav) s.fav - w.id else s.fav + w.id; s.save() }
            "back" -> s.pop()
        }
    }

    @Composable override fun Draw(s: Shore) = Sheet(s, "Wallpaper") {
        val l = list(s); val ink = s.ink
        val at = if (i < 0) l.indexOfFirst { it.id == s.wall }.coerceAtLeast(0) else i
        val shift = animated(((at / 5 - 1).coerceAtLeast(0) * 240f), s, 220)
        Box(Modifier.at(112f, 200f).size(1696.dp, 750.dp).clip(RoundedCornerShape(0.dp))) {
            l.forEachIndexed { n, w ->
                val y = (n / 5) * 240f - shift
                if (y > -240f && y < 750f) Box(Modifier.at((n % 5) * 344f, y)) {
                    val f = animated(if (n == at) 1f else 0f, s, 140)
                    Column {
                        Box(Modifier.size(320.dp, 180.dp).graphicsLayer { scaleX = 1f + .04f * f; scaleY = 1f + .04f * f }
                            .clip(RoundedCornerShape(20.dp)).border((3 * f).dp, ink.solid.copy(alpha = f), RoundedCornerShape(20.dp))) {
                            Photo(Catalog.image(s.ctx, w.thumb), Modifier.fillMaxSize(), 0)
                            if (w.id in s.fav) Box(Modifier.padding(12.dp).wrapContentSize()) { Txt("♥", 26f, Color.White, translate = false, shadow = true) }
                        }
                        Txt(w.name, 24f, if (w.id == s.wall) ink.ink else ink.mute, 500, modifier = Modifier.padding(top = 10.dp, start = 4.dp).width(320.dp), translate = false)
                    }
                }
            }
        }
        Box(Modifier.at(140f, 968f)) { OkHint(s, "Sets the wallpaper. Hold OK to add it to your favourites.") }
    }
}
