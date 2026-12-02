package app.cleanframe.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Names a folder can take with the remote; the phone isn't needed. */
val FOLDER_NAMES = listOf("Games", "Kids", "Music", "Films and TV", "Sports", "News", "Streaming", "Favourites", "Tools")

/** A folder's mark: up to four of its apps, small, in a 2×2 grid on a soft square. */
@Composable
fun FolderMark(s: Shore, id: String, w: Dp, h: Dp, color: Color) {
    val apps = s.folders[id]?.apps.orEmpty().take(4).mapNotNull { s.app(it) }
    val side = h; val cell = side * .42f; val gap = side * .06f
    Box(Modifier.size(w, h), contentAlignment = Alignment.Center) {
        Box(Modifier.size(side).clip(RoundedCornerShape(side * .24f)).background(color.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                apps.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) { row.forEach { a -> AppMark(s, a, cell, cell, color) } }
                }
            }
        }
    }
}

/** An open folder: its apps on the All apps grid. OK opens one; a long OK takes it out of the folder. */
class FolderScreen(val id: String) : Screen() {
    var i by mutableIntStateOf(0)
    fun list(s: Shore) = s.folders[id]?.apps.orEmpty().filter { Kids.allowed(s, it) }.mapNotNull { s.app(it) }

    override fun key(s: Shore, k: String) {
        val l = list(s); if (l.isEmpty()) { s.pop(); return }
        i = i.coerceIn(0, l.size - 1)
        when (k) {
            "left" -> if (i % 5 > 0) i--
            "right" -> if (i % 5 < 4 && i < l.size - 1) i++
            "up" -> if (i >= 5) i -= 5
            "down" -> if (i + 5 < l.size) i += 5 else if (i / 5 < (l.size - 1) / 5) i = l.size - 1
            "ok" -> s.launch(l[i].id)
            "hold" -> if (!s.kids) { val a = l[i]; s.guarded { s.push(MessageScreen(s.nameOf(a), "", listOf(
                "Open" to { x: Shore -> x.launch(a.id) },
                "Take out of folder" to { x: Shore -> if (x.takeOut(a.id) && x.folders[id] == null) x.pop() }))) } }
            "back" -> s.pop()
        }
    }

    @Composable override fun Draw(s: Shore) = Sheet(s, s.folders[id]?.name ?: "") {
        val l = list(s); val ink = s.ink
        Box(Modifier.at(112f, 232f)) {
            l.forEachIndexed { n, a ->
                val f = animated(if (n == i) 1f else 0f, s, 140)
                Box(Modifier.at((n % 5) * 344f, (n / 5) * 240f).size(320.dp, 216.dp).plate(f, ink, s.photo, 32.dp)) {
                    Box(Modifier.at(100f, 30f).alpha(.88f + .12f * f).graphicsLayer { translationY = -3f * f * density; scaleX = 1 + .04f * f; scaleY = 1 + .04f * f }) {
                        AppMark(s, a, 120.dp, 72.dp, ink.ink, glyph = 58.dp)
                    }
                    Box(Modifier.at(12f, 114f).width(296.dp), contentAlignment = Alignment.TopCenter) { Txt(s.nameOf(a), 34f, ink.ink, 500, spacing = -.6f, lineHeight = 44f, translate = false) }
                }
            }
        }
        Box(Modifier.at(140f, 968f)) { OkHint(s, if (s.kids) "Opens." else "Opens. Hold OK to take an app out of the folder.") }
    }
}

/** Move to a folder: one of the folders on Home, or a new one with a name from the list. */
class FolderPickScreen(val app: String, val rename: String = "") : Screen() {
    var i by mutableIntStateOf(0)
    private fun rows(s: Shore): List<Pair<String, (Shore) -> Unit>> =
        if (rename.isNotEmpty()) FOLDER_NAMES.map { n -> n to { sh: Shore -> sh.renameFolder(rename, T(n)); sh.pop() } }
        else s.folders.entries.filter { s.home.contains(it.key) }.map { (fid, f) -> T("Add to") + " " + f.name to { sh: Shore -> sh.pop(); if (sh.moveToFolder(app, fid)) sh.note = T("Moved to") + " " + f.name } } +
            FOLDER_NAMES.map { n -> T("New folder") + ": " + T(n) to { sh: Shore -> sh.pop(); if (sh.moveToFolder(app, null, T(n))) sh.note = T("Moved to") + " " + T(n) } }

    override fun key(s: Shore, k: String) {
        val r = rows(s)
        when (k) {
            "up" -> if (i > 0) i--
            "down" -> if (i < r.size - 1) i++
            "ok" -> r.getOrNull(i)?.second?.invoke(s)
            "back", "left" -> s.pop()
        }
    }

    @Composable override fun Draw(s: Shore) = Sheet(s, if (rename.isNotEmpty()) "Rename folder" else "Move to a folder", s.app(rename.ifEmpty { app })?.let { s.nameOf(it) } ?: "") {
        val r = rows(s); val ink = s.ink
        val first = (i - 6).coerceIn(0, (r.size - 8).coerceAtLeast(0))
        Column(Modifier.at(112f, 232f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            r.drop(first).take(8).forEachIndexed { n, (label, _) ->
                FocusRow(s, first + n == i, Modifier.size(1000.dp, 80.dp)) { fg, _ ->
                    Box(Modifier.padding(horizontal = 32.dp).height(80.dp), contentAlignment = Alignment.CenterStart) { Txt(label, 32f, fg, 500, translate = false) }
                }
            }
        }
        Box(Modifier.at(140f, 968f)) { OkHint(s, if (rename.isNotEmpty()) "Choose a name." else "A folder holds up to twelve apps and takes one place on Home.") }
    }
}
