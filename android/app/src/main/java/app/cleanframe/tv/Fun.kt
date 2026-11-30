package app.cleanframe.tv

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.Calendar

/**
 * Sleep timer. With the Shore Home button on (HomeButtonService), the TV goes to standby. Without it, an alarm pauses
 * what's playing and shows the screensaver instead.
 */
object Sleep {
    const val MINUTES = "15,30,45,60,90,120"
    private fun prefs(c: Context) = c.getSharedPreferences("sleep", Context.MODE_PRIVATE)
    fun at(c: Context): Long {
        val svc = HomeButtonService.sleepLeft().takeIf { it > 0 }?.let { System.currentTimeMillis() + it } ?: 0L
        return maxOf(svc, prefs(c).getLong("at", 0L).takeIf { it > System.currentTimeMillis() } ?: 0L)
    }
    private fun pending(c: Context) = PendingIntent.getBroadcast(c, 0, Intent(c, SleepReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun set(c: Context, minutes: Int) {
        val am = c.getSystemService(AlarmManager::class.java)
        am.cancel(pending(c)); HomeButtonService.sleepIn(0); prefs(c).edit().putLong("at", 0L).apply()
        if (minutes <= 0 || HomeButtonService.sleepIn(minutes)) return
        val at = System.currentTimeMillis() + minutes * 60_000L
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(c))
        prefs(c).edit().putLong("at", at).apply()
    }

    /** "45 min left" for Settings. */
    fun left(c: Context): String {
        val at = at(c); if (at == 0L) return "Off"
        val m = ((at - System.currentTimeMillis()) / 60_000L + 1).toInt()
        return if (m >= 60) T("${m / 60} hr ${m % 60} min left") else T("$m min left")
    }

    fun fire(c: Context) {
        prefs(c).edit().putLong("at", 0L).apply()
        val am = c.getSystemService(AudioManager::class.java)
        for (a in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) am.dispatchMediaKeyEvent(KeyEvent(a, KeyEvent.KEYCODE_MEDIA_PAUSE))
        // Android may not let Shore come to the front from the background; the pause above still happens.
        runCatching { c.startActivity(Intent(c, HomeActivity::class.java).putExtra(Shell.EXTRA_SAVER, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
    }
}

class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Sleep.fire(c)
}

/** Click sounds (sounds): Android's own navigation sounds, quietly, for remote presses in Shore. */
object Clicks {
    fun play(s: Shore, k: String) {
        if (!s.on("sounds")) return
        val fx = when (k) { "left" -> AudioManager.FX_FOCUS_NAVIGATION_LEFT; "right" -> AudioManager.FX_FOCUS_NAVIGATION_RIGHT
            "up" -> AudioManager.FX_FOCUS_NAVIGATION_UP; "down" -> AudioManager.FX_FOCUS_NAVIGATION_DOWN; "ok", "hold" -> AudioManager.FX_KEY_CLICK
            "back" -> AudioManager.FX_KEYPRESS_RETURN; else -> return }
        s.ctx.getSystemService(AudioManager::class.java)?.playSoundEffect(fx, .35f)
    }
}

/** Day and night themes: a built-in theme for the day and one for the Night hours (nhours), switched as the hours change. */
object ThemeClock {
    fun day(s: Shore) = s.prefs.getString("themeDay", "") ?: ""
    fun night(s: Shore) = s.prefs.getString("themeNight", "") ?: ""
    fun pick(s: Shore, which: String, id: String) { s.prefs.edit().putString(which, id).remove("themeLast").apply(); tick(s) }

    fun isNight(s: Shore): Boolean {
        val (a, b) = s.v("nhours").split("-").map { it.toIntOrNull() ?: 0 }
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (a > b) h >= a || h < b else h in a until b
    }

    /** Called every minute: applies only when the wanted theme changes, so a change made by hand stays until the next switch. */
    fun tick(s: Shore) {
        val want = if (isNight(s)) night(s) else day(s)
        if (want.isEmpty() || day(s).isEmpty() || night(s).isEmpty() || s.prefs.getString("themeLast", "") == want) return
        s.prefs.edit().putString("themeLast", want).apply()
        if (Themes.ALL.any { it.first == want }) Themes.apply(s, want)
    }
}

/** Kids mode: Home shows only the chosen apps, without All apps; Settings and leaving it need the PIN. */
object Kids {
    fun on(s: Shore) = s.kids
    fun allowed(s: Shore, id: String) = !s.kids || id in s.kidsApps
    fun set(s: Shore, on: Boolean) { s.kids = on; s.unlocked = false; s.prefs.edit().putBoolean("kids", on).apply(); if (on) s.goHome() }
    fun toggleApp(s: Shore, id: String) { s.kidsApps = if (id in s.kidsApps) s.kidsApps - id else s.kidsApps + id; s.prefs.edit().putStringSet("kidsApps", s.kidsApps.toSet()).apply() }
}

/** Double Home: the apps you used last, big, to jump back into one. */
class SwitcherScreen : Screen() {
    override val sheet = false
    var i by mutableIntStateOf(0)
    private fun apps(s: Shore) = s.used.mapNotNull { s.app(it) }.filter { Kids.allowed(s, it.id) }.take(6)
    override fun key(s: Shore, k: String) {
        val a = apps(s)
        when (k) {
            "left" -> if (i > 0) i--
            "right" -> if (i < a.size - 1) i++
            "ok" -> a.getOrNull(i)?.let { s.pop(); s.launch(it.id) }
            "back", "up", "down" -> s.pop()
        }
    }

    @Composable
    override fun Draw(s: Shore) {
        val a = apps(s)
        Box(Modifier.fillMaxSize().background(Color(0xD9000000))) {
            Box(Modifier.at(140f, 250f)) { Txt(if (a.isEmpty()) "No apps opened yet" else "Jump back in", 56f, Color.White, 600, spacing = -1.2f) }
            val size = 240f; val pitch = 276f; val x0 = (1920f - (a.size * pitch - (pitch - size))) / 2f
            a.forEachIndexed { n, app ->
                val f by animateFloatAsState(if (n == i) 1f else 0f, label = "sw")
                val sz = size * (1f + .1f * f); val c = tileColor(app)
                Box(Modifier.at(x0 + n * pitch - (sz - size) / 2, 440f - (sz - size) / 2).size(sz.dp).clip(RoundedCornerShape(36.dp))
                    .background(Brush.linearGradient(listOf(c, c.copy(alpha = .78f))))
                    .then(if (n == i) Modifier.border(6.dp, Color.White, RoundedCornerShape(36.dp)) else Modifier)) {
                    AppMark(s, app, (sz * .5f).dp, (sz * .5f).dp, Color.White, Modifier.at(sz * .25f, sz * .25f))
                }
                if (n == i) Box(Modifier.at(x0 + n * pitch, 720f)) { Txt(s.nameOf(app), 34f, Color.White, 600, translate = false, maxLines = 1, modifier = Modifier.size(size.dp, 48.dp)) }
            }
            Box(Modifier.at(140f, 960f)) { Txt("Press Home twice from anywhere to come back here", 26f, Color(0xB3FFFFFF)) }
        }
    }
}

/** A soft light in the focused app's colour behind Home (glow), for Dock and Console. */
@Composable
fun AppGlow(s: Shore, a: AppEntry?) {
    if (a == null || !s.on("glow")) return
    val c by androidx.compose.animation.animateColorAsState(tileColor(a), androidx.compose.animation.core.tween(if (s.calm) 0 else 600), label = "glow")
    val strength = if (s.v("bg") == "light") .3f else .62f
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val o = Offset(size.width * .72f, size.height * .05f)
        drawRect(Brush.radialGradient(listOf(c.copy(alpha = strength), c.copy(alpha = strength * .35f), Color.Transparent), o, size.width * .7f))
    }
}

/** New Year: fireworks over Home from 23:58 on 31 December to 00:15 on 1 January. Full performance tier only. */
@Composable
fun Fireworks(s: Shore) {
    s.minute
    val now = Calendar.getInstance(); val m = now.get(Calendar.MONTH); val d = now.get(Calendar.DAY_OF_MONTH)
    val hm = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    if (s.calm || !(m == 11 && d == 31 && hm >= 23 * 60 + 58 || m == 0 && d == 1 && hm < 15)) return
    var t by remember { mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { t = (it - start) / 1e9f }
    }
    val colors = listOf(0xFFFFD166, 0xFFEF476F, 0xFF06D6A0, 0xFF4CC9F0, 0xFFF72585, 0xFFFFFFFF).map { Color(it) }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        // A burst every 0.7 s, each lasting 2.4 s; position and colour from the burst number.
        val first = ((t - 2.4f) / .7f).toInt().coerceAtLeast(0); val last = (t / .7f).toInt()
        for (b in first..last) {
            val age = t - b * .7f; if (age < 0f || age > 2.4f) continue
            val r = java.util.Random(b * 7919L)
            val cx = size.width * (.12f + r.nextFloat() * .76f); val cy = size.height * (.12f + r.nextFloat() * .38f)
            val c = colors[r.nextInt(colors.size)]
            val k = (age / 2.4f); val reach = 260f * (1f - (1f - k) * (1f - k)); val alpha = (1f - k).coerceIn(0f, 1f)
            for (p in 0 until 36) {
                val ang = p * (Math.PI * 2 / 36).toFloat() + r.nextFloat() * .1f
                val x = cx + kotlin.math.cos(ang) * reach; val y = cy + kotlin.math.sin(ang) * reach + 90f * k * k
                drawCircle(c.copy(alpha = alpha), 4.5f * (1f - k * .6f), Offset(x, y))
            }
        }
    }
}
