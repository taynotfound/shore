package app.cleanframe.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Watch time: which apps were on screen today and over the last seven days, counted by the Home button service.
 * Nothing leaves the TV. Settings › TV › Watch time.
 */
object WatchTime {
    private val DAY = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
    fun dayKey(daysAgo: Int): String = DAY.format(Date(System.currentTimeMillis() - daysAgo * 86_400_000L))

    /** {date: {package: minutes}}. */
    fun history(s: Shore): JSONObject = runCatching { JSONObject(s.bridge.screenHistory()) }.getOrDefault(JSONObject())

    fun minutes(day: JSONObject?): Map<String, Int> =
        if (day == null) emptyMap() else day.keys().asSequence().associateWith { day.optInt(it) }.filterValues { it > 0 }

    /** "1 hr 20 min", "45 min" or "Under a minute". */
    fun span(m: Int): String = when { m <= 0 -> T("Under a minute"); m < 60 -> T("$m min"); else -> T("${m / 60} hr ${m % 60} min") }

    fun todayLine(s: Shore): String {
        val m = minutes(history(s).optJSONObject(dayKey(0))).values.sum()
        return if (m == 0) "What was on screen today and this week" else T("Today") + " · " + span(m)
    }
}

class WatchTimeScreen : Screen() {
    var view by mutableIntStateOf(0) // 0 today, 1 this week

    override fun key(s: Shore, k: String) {
        when (k) { "left" -> view = 0; "right" -> view = 1; "back" -> s.pop() }
    }

    @Composable override fun Draw(s: Shore) = Sheet(s, "Watch time", "TV") {
        val ink = s.ink
        val h = remember(s.minute) { WatchTime.history(s) }
        val service = remember(s.minute) { runCatching { JSONObject(s.bridge.remoteInfo()).optBoolean("service") }.getOrDefault(false) }
        HeadButtons(s, listOf("" to "Today", "" to "This week"), view)
        // Per app: today, or the sum of seven days.
        val days = (0..6).map { WatchTime.minutes(h.optJSONObject(WatchTime.dayKey(it))) }
        val per = if (view == 0) days[0] else days.flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        val rows = per.entries.mapNotNull { (pkg, m) -> s.installed.firstOrNull { it.pkg == pkg }?.let { it to m } }.sortedByDescending { it.second }.take(7)
        val total = rows.sumOf { it.second }
        Box(Modifier.at(140f, 220f)) {
            Txt(if (total == 0) (if (service) "Nothing yet. Time counts while an app is on screen." else "Turn on “Shore Home button” in Settings › System › Accessibility to count watch time.")
                else (if (view == 0) T("Today") else T("Last 7 days")) + " · " + WatchTime.span(total), 30f, ink.mute, 500, spacing = -.2f, translate = total == 0)
        }
        // This week: one column per day, today on the right.
        if (view == 1) Row(Modifier.at(1180f, 300f).height(260.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.Bottom) {
            val sums = days.map { it.filterKeys { k -> s.installed.any { a -> a.pkg == k } }.values.sum() }.reversed()
            val max = (sums.maxOrNull() ?: 0).coerceAtLeast(60)
            sums.forEachIndexed { n, m ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.width(56.dp).height((200f * m / max).coerceAtLeast(4f).dp).clip(RoundedCornerShape(12.dp)).background(if (n == 6) ink.ink else ink.ink.copy(alpha = .35f)))
                    Txt(SimpleDateFormat("EEE", Locale.getDefault()).format(Date(System.currentTimeMillis() - (6 - n) * 86_400_000L)), 22f, ink.mute, 500,
                        modifier = Modifier.padding(top = 12.dp), translate = false)
                }
            }
        }
        val maxApp = (rows.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
        Column(Modifier.at(140f, 300f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { (a, m) ->
                Row(Modifier.height(72.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(96.dp), contentAlignment = Alignment.Center) { AppMark(s, a, 84.dp, 56.dp, ink.ink, glyph = 46.dp) }
                    Column(Modifier.padding(start = 20.dp).width(860.dp)) {
                        Row { Txt(s.nameOf(a), 30f, ink.ink, 500, spacing = -.3f, translate = false, modifier = Modifier.width(600.dp)); Txt(WatchTime.span(m), 26f, ink.mute, 500, translate = false) }
                        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(ink.ink.copy(alpha = .1f))) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(m.toFloat() / maxApp).clip(RoundedCornerShape(5.dp)).background(ink.ink.copy(alpha = .8f)))
                        }
                    }
                }
            }
        }
        Box(Modifier.at(140f, 968f)) { OkHint(s, "Left and right switch between today and this week. Counted on this TV only.") }
    }
}
