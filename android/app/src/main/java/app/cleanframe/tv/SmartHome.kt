package app.cleanframe.tv

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Home Assistant on the TV, ported from addons/homeassistant.js and homeassistant-ui.js: HomeAssistant.java's
 * areas and states become rooms of chips, cameras, the indoor reading and the doorbell. Camera views are
 * stills refreshed about once a second (camera_proxy), not WebRTC.
 */
object Ha {
    private val DOMAIN_ORDER = listOf("light", "switch", "fan", "climate", "media_player", "lock", "cover", "vacuum", "humidifier", "alarm_control_panel", "binary_sensor", "sensor", "event")
    private val TOGGLE = setOf("light", "switch", "fan", "lock"); private val LIT = setOf("light", "switch", "fan")
    private val COLOR_MODES = setOf("hs", "xy", "rgb", "rgbw", "rgbww")
    private val WORDS = mapOf("cool" to "Cooling", "heat" to "Heating", "heat_cool" to "Auto", "auto" to "Auto", "dry" to "Drying", "fan_only" to "Fan", "playing" to "Playing",
        "paused" to "Paused", "idle" to "Idle", "standby" to "Standby", "open" to "Open (door)", "closed" to "Closed", "opening" to "Opening", "closing" to "Closing",
        "locked" to "Locked", "unlocked" to "Unlocked", "jammed" to "Jammed", "cleaning" to "Cleaning", "docked" to "Docked", "returning" to "Returning",
        "on" to "On (light)", "off" to "Off (light)", "home" to "Home", "away" to "Away", "disarmed" to "Disarmed", "armed_home" to "Armed home",
        "armed_away" to "Armed away", "armed_night" to "Armed night", "triggered" to "Triggered")
    val WHITES = listOf(Triple("Warm white", 2700, Color(0xFFFFBF7A)), Triple("Soft white", 3500, Color(0xFFFFD6A8)), Triple("Daylight", 5000, Color(0xFFFFF0DC)), Triple("Cool white", 6500, Color(0xFFE4ECFF)))
    val HUES = listOf("Red" to 0, "Orange" to 28, "Yellow" to 50, "Green" to 125, "Teal" to 175, "Blue" to 225, "Purple" to 275, "Pink" to 325)
    val MODES = mapOf("off" to "Off", "heat" to "Heat", "cool" to "Cool", "heat_cool" to "Heat and cool", "auto" to "Auto", "dry" to "Dry", "fan_only" to "Fan only")
    val ACTIONS = mapOf("heating" to "Heating", "cooling" to "Cooling", "drying" to "Drying", "fan" to "Fan", "preheating" to "Preheating", "defrosting" to "Defrosting")

    class Ctl(val kind: String, val on: Boolean = false, val b: Int? = null, val color: Boolean = false, val temp: Boolean = false, val hs: Pair<Double, Double>? = null,
              val k: Int? = null, val kmin: Int = 2000, val kmax: Int = 6500, val mode: String = "", val modes: List<String> = emptyList(),
              val target: Double? = null, val lo: Double? = null, val hi: Double? = null, val now: Double? = null, val action: String = "",
              val min: Double = 7.0, val max: Double = 35.0, val step: Double = .5)
    class Item(val id: String, val name: String, val room: String, val state: String, val active: Boolean, val toggle: Boolean, val off: Boolean, val lit: Boolean, val control: Ctl?, val domain: String)
    class Room(val name: String, val on: Int, val items: List<Item>)
    class Cam(val id: String, val name: String, val room: String, val off: Boolean)
    class Indoor(val temp: Double?, val f: Boolean, val humidity: Double?)
    class Model(val status: String, val error: String, val configured: Boolean, val url: String, val areas: List<String>, val selected: List<String>,
                val rooms: List<Room>, val cams: List<Cam>, val indoor: Indoor?, val unavailable: List<String>, val open: List<String> = emptyList())

    /** Guesses made on OK, shown until fresh states arrive, so a chip answers at once. */
    private val overrides = HashMap<String, JSONObject>()
    var ver by mutableIntStateOf(0)
    private var lastAt = -1L

    /** "Open (door)": a key apart from the verb, shown as "Open" where no translation has it. */
    fun TT(key: String): String { val w = T(key); return if (w == key) key.replace(Regex(" \\(.*\\)$"), "") else w }
    private fun cap(s: String) = s.replace('_', ' ').replaceFirstChar { it.uppercase() }
    private fun num(v: Double) = if (abs(v) >= 10) v.roundToInt().toString() else ((v * 10).roundToInt() / 10.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
    private fun numeric(s: String) = Regex("^-?\\d+(\\.\\d+)?$").matches(s)
    private fun word(s: String) = TT(WORDS[s] ?: cap(s))
    private fun whenOf(s: String): Long = runCatching { SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(s.take(19))!!.time }.getOrDefault(0L)
    private fun ago(t: Long): String { val m = ((System.currentTimeMillis() - t) / 60000).coerceAtLeast(0)
        return when { m < 1 -> "Just now"; m < 60 -> "$m min ago"; m < 1440 -> "${m / 60} hr ago"; m < 2880 -> "Yesterday"; else -> "${m / 1440} days ago" } }
    fun degrees(v: Double?) = if (v == null) "–" else (if (abs(v) >= 100 || v % 1.0 == 0.0) v.roundToInt().toString() else String.format(Locale.US, "%.1f", v)) + "°"
    private fun fin(o: JSONObject, k: String): Double? = if (o.has(k) && !o.isNull(k)) o.optDouble(k).takeIf { it.isFinite() } else null
    private fun strs(a: JSONArray?) = (0 until (a?.length() ?: 0)).mapNotNull { a!!.opt(it) as? String }

    private fun entry(id: String, st: JSONObject): JSONObject {
        val e = JSONObject(st.toString()).put("id", id).put("d", id.substringBefore('.'))
        overrides[id]?.let { o -> o.keys().forEach { e.put(it, o.get(it)) } }
        return e
    }

    private fun stateText(e: JSONObject): String {
        val s = e.optString("s"); val d = e.optString("d"); val c = e.optString("c"); val on = s == "on"
        if (s == "unavailable" || s == "unknown") return T("Unavailable")
        if (d == "climate") return fin(e, "t")?.let { word(s) + " · " + num(it) + "°" } ?: word(s)
        if (d == "light" && on && fin(e, "b") != null) return "${fin(e, "b")!!.roundToInt()}%"
        if (d == "binary_sensor") return TT(when {
            Regex("^(motion|occupancy|presence|moving|sound|vibration)$").matches(c) -> if (on) "Detected" else "Clear (motion)"
            Regex("^(door|window|opening|garage_door)$").matches(c) -> if (on) "Open (door)" else "Closed"
            c == "connectivity" -> if (on) "Connected" else "Offline"
            c == "battery" -> if (on) "Low" else "Normal"
            else -> if (on) "On (light)" else "Off (light)" })
        if (d == "event" || d == "sensor" && c == "timestamp") { val t = whenOf(s); return if (t > 0) T(ago(t)) else "—" }
        if (d == "sensor") {
            if (!numeric(s)) return cap(s)
            val n = s.toDouble(); val u = e.optString("u")
            return if (c == "temperature") num(n) + "°" else if (u == "%") num(n) + "%" else if (u.isNotEmpty()) num(n) + " " + u else num(n)
        }
        return word(s)
    }

    private fun isActive(e: JSONObject): Boolean { val s = e.optString("s")
        return when (e.optString("d")) { "light", "switch", "fan", "binary_sensor" -> s == "on"; "media_player" -> s == "playing" || s == "on"
            "climate" -> s != "off" && s != "unavailable"; "lock" -> s == "locked"; "cover" -> s == "open"; "vacuum" -> s == "cleaning"; else -> false } }

    /** "Living Room Lamp" in the Living Room is "Lamp". */
    private fun displayName(e: JSONObject, room: String): String {
        var name = e.optString("n").ifEmpty { e.optString("id") }; val low = room.lowercase()
        while (name.length > room.length && name.lowercase().startsWith(low)) name = name.substring(room.length).trimStart(' ', ':', '·', '-')
        if (name.lowercase() == low) name = when (e.optString("d")) { "climate" -> T("Thermostat"); "media_player" -> T("Speaker"); else -> TT(cap(e.optString("d")) + " (device)") }
        return name.replaceFirstChar { it.uppercase() }
    }

    private fun climateSensor(e: JSONObject) = e.optString("d") == "sensor" && (e.optString("c") == "temperature" || e.optString("c") == "humidity")

    /** What a long OK can adjust: brightness and colour on a light, target and mode on a thermostat. */
    private fun controlOf(e: JSONObject): Ctl? {
        val s = e.optString("s"); val d = e.optString("d"); val cm = strs(e.optJSONArray("cm"))
        if (s == "unavailable" || s == "unknown" && d != "climate") return null
        if (d == "light") {
            val color = cm.any { it in COLOR_MODES }; val temp = "color_temp" in cm
            if (!(color || temp || cm.any { it != "onoff" })) return null
            val hs = e.optJSONArray("hs")?.takeIf { it.length() == 2 }?.let { it.optDouble(0, 0.0) to it.optDouble(1, 0.0) }
            return Ctl("light", s == "on", fin(e, "b")?.roundToInt(), color, temp, hs, fin(e, "k")?.roundToInt(), fin(e, "kmin")?.roundToInt() ?: 2000,
                fin(e, "kmax")?.roundToInt() ?: 6500, e.optString("mode"))
        }
        if (d == "climate") {
            val modes = strs(e.optJSONArray("hm"))
            if (modes.isEmpty() && fin(e, "tt") == null) return null
            val max = fin(e, "tmax"); val f = max != null && max > 45
            return Ctl("climate", mode = s, modes = modes, target = fin(e, "tt"), lo = fin(e, "tlo"), hi = fin(e, "thi"), now = fin(e, "t"), action = e.optString("act"),
                min = fin(e, "tmin") ?: if (f) 45.0 else 7.0, max = max ?: if (f) 95.0 else 35.0, step = fin(e, "ts") ?: if (f) 1.0 else .5)
        }
        return null
    }

    fun model(): Model {
        ver
        val i = Info.ha; val at = i.optLong("at")
        if (at != lastAt) { lastAt = at; overrides.clear() } // fresh states replace the guesses made on OK
        val states = i.optJSONObject("states") ?: JSONObject(); val chosen = strs(i.optJSONArray("selected"))
        val areas = i.optJSONArray("areas") ?: JSONArray()
        val rooms = mutableListOf<Room>(); val cams = mutableListOf<Cam>(); val gone = mutableListOf<String>(); var indoor: Indoor? = null
        val open = mutableListOf<String>()
        val names = mutableListOf<String>()
        for (n in 0 until areas.length()) {
            val a = areas.optJSONObject(n) ?: continue; val room = a.optString("name"); names += room
            if (chosen.isNotEmpty() && room !in chosen) continue
            val ents = strs(a.optJSONArray("ids")).filter { it.indexOf('.') > 0 && states.has(it) }.map { entry(it, states.getJSONObject(it)) }
            ents.forEach { e -> if (e.optString("d") == "camera") { val nm = displayName(e, room)
                cams += Cam(e.optString("id"), if (nm == TT("Camera (device)")) room else nm, room, e.optString("s") == "unavailable") } }
            ents.forEach { e -> if (e.optString("s") == "unavailable" && !climateSensor(e) && e.optString("d") != "event") gone += e.optString("n").ifEmpty { e.optString("id") } }
            // Open doors and windows, for the Widgets card ("Front Door · Open").
            ents.forEach { e -> if (e.optString("d") == "binary_sensor" && e.optString("c") in setOf("door", "window", "opening", "garage_door") && e.optString("s") == "on")
                open += e.optString("n").ifEmpty { e.optString("id") } + " · " + TT("Open (door)") }
            if (indoor == null) { // the first room with a reading supplies both
                val t = ents.firstOrNull { climateSensor(it) && it.optString("c") == "temperature" && numeric(it.optString("s")) }
                val h = ents.firstOrNull { climateSensor(it) && it.optString("c") == "humidity" && numeric(it.optString("s")) }
                if (t != null || h != null) indoor = Indoor(t?.optString("s")?.toDouble(), t?.optString("u")?.contains("F") == true, h?.optString("s")?.toDouble())
            }
            val items = ents.filter { it.optString("d") != "camera" && !climateSensor(it) }.sortedWith(compareBy<JSONObject>(
                { DOMAIN_ORDER.indexOf(it.optString("d")).let { p -> if (p < 0) 99 else p } }, { it.optString("n").lowercase() })).map { e ->
                val d = e.optString("d"); val s = e.optString("s")
                Item(e.optString("id"), displayName(e, room), room, stateText(e), isActive(e), d in TOGGLE && s != "unavailable", s == "unavailable", d in LIT && s == "on", controlOf(e), d)
            }
            if (items.isNotEmpty()) rooms += Room(room, items.count { it.lit }, items)
        }
        return Model(i.optString("status"), i.optString("error"), i.optBoolean("configured"), i.optString("url"), names, chosen, rooms, cams, indoor, gone, open)
    }

    fun shown(s: Shore) = s.on("aha") && Info.ha.optBoolean("configured") && Info.ha.optBoolean("enabled")

    fun status(s: Shore): String {
        val i = Info.ha; val st = i.optString("status"); val e = i.optString("error")
        return when {
            !s.on("aha") -> "Off"
            !i.optBoolean("configured") || st == "setup" -> "Set up on your phone"
            st == "error" -> when (e) { "auth" -> "Home Assistant refused the token"; "network" -> "Couldn’t reach Home Assistant"; else -> "Home Assistant didn’t answer as expected" }
            st != "ok" -> "Connecting…"
            else -> model().rooms.size.let { if (it == 1) "1 room" else "$it rooms" }
        }
    }

    /** "Inside 21° · 48%" under the clock, in the weather's unit. */
    fun inside(s: Shore): String {
        val ind = (if (shown(s)) model().indoor else null) ?: return ""
        val parts = mutableListOf<String>()
        ind.temp?.let { var t = it; val wantF = s.v("wunit") == "f"; if (ind.f != wantF) t = if (ind.f) (t - 32) * 5 / 9 else t * 9 / 5 + 32; parts += "${t.roundToInt()}°" }
        ind.humidity?.let { parts += "${it.roundToInt()}%" }
        return T("Inside") + " " + parts.joinToString(" · ")
    }

    fun find(id: String) = model().rooms.flatMap { it.items }.firstOrNull { it.id == id }

    fun toggle(s: Shore, it: Item) {
        val now = it.active
        overrides.getOrPut(it.id) { JSONObject() }.put("s", if (it.domain == "lock") (if (now) "unlocked" else "locked") else if (it.lit) "off" else "on")
        ver++; s.bridge.haToggle(it.id)
    }

    fun set(s: Shore, id: String, service: String, data: JSONObject, guess: JSONObject) {
        val o = overrides.getOrPut(id) { JSONObject() }; guess.keys().forEach { o.put(it, guess.get(it)) }
        ver++; s.bridge.haCall(id, service, data.toString())
    }

    /** Doorbell: what can ring (event entities first, those Home Assistant calls doorbells before the rest) and the cameras to show. */
    fun doorbells(): List<Pair<String, String>> {
        val st = Info.ha.optJSONObject("states") ?: return emptyList()
        return st.keys().asSequence().mapNotNull { id -> val e = st.getJSONObject(id); val d = id.substringBefore('.'); val c = e.optString("c")
            val bellish = c == "doorbell" || Regex("door.?bell|ding|\\bring\\b|klingel|sonnette|timbre|deurbel|dzwonek|дзвін", RegexOption.IGNORE_CASE).containsMatchIn(id + " " + e.optString("n"))
            if (d == "event" || d == "binary_sensor" && bellish) Triple(id, e.optString("n").ifEmpty { id }, (if (c == "doorbell") 0 else if (bellish) 1 else 2) + (if (d == "event") 0 else 3)) else null
        }.sortedWith(compareBy({ it.third }, { it.second.lowercase() })).map { it.first to it.second }.toList()
    }
    fun cameras(): List<Pair<String, String>> { val st = Info.ha.optJSONObject("states") ?: return emptyList()
        return st.keys().asSequence().filter { it.startsWith("camera.") }.map { it to st.getJSONObject(it).optString("n").ifEmpty { it } }.toList() }
    fun label(list: List<Pair<String, String>>, id: String) = list.firstOrNull { it.first == id }?.second ?: id

    /** The area list stored as "all" when every room is shown, so new rooms appear by themselves. */
    fun toggleArea(s: Shore, name: String) {
        val m = model(); val list = (if (m.selected.isEmpty()) m.areas else m.selected).toMutableList()
        if (name in list) { if (list.size == 1) return; list.remove(name) } else list += name
        s.bridge.haAreas(JSONArray(if (list.size == m.areas.size) emptyList() else list).toString())
    }

    private var bell: Screen? = null
    /** A ring while Shore is in front: the door camera over whatever is on screen, or a note without one. Closes itself after two minutes. */
    fun rang(s: Shore, json: String) {
        val e = runCatching { JSONObject(json) }.getOrNull() ?: return
        if (!shown(s)) return
        while (s.stack.lastOrNull().let { it is SaverScreen || it === bell }) s.pop()
        val cam = e.optString("camera")
        val t: Screen = if (cam.isNotEmpty()) CameraScreen(cam, label(cameras(), cam), true)
            else MessageScreen("Someone’s at the door", e.optString("name"), listOf("OK" to { sh: Shore -> sh.pop() }))
        bell = t; s.push(t)
        Handler(Looper.getMainLooper()).postDelayed({ if (s.stack.lastOrNull() === t) s.pop() }, 120_000)
    }
}

/** Smart home: rooms in rows of chips on the left, cameras on the right. OK switches; a long OK adjusts lights and thermostats. */
class SmartHomeScreen : Screen() {
    var l by mutableIntStateOf(0)
    var i by mutableIntStateOf(0)
    var zone by mutableStateOf("rooms")
    var c by mutableIntStateOf(0)

    private class Line(val room: Ha.Room, val first: Boolean, val items: List<Ha.Item>, val y: Float)
    private fun lines(m: Ha.Model): Pair<List<Line>, Float> {
        val out = mutableListOf<Line>(); var y = 0f
        m.rooms.forEach { r -> r.items.chunked(PER).forEachIndexed { n, chunk ->
            if (n == 0) { if (out.isNotEmpty()) y += GAP; y += HEAD }
            out += Line(r, n == 0, chunk, y); y += LINE } }
        return out to y
    }

    override fun key(s: Shore, k: String) {
        val m = Ha.model(); val (ls, _) = lines(m)
        if (k != "ok" && k != "hold") s.note = null
        if (zone == "cams") when (k) {
            "up" -> if (c > 0) c--
            "down" -> if (c < m.cams.size - 1) c++
            "left" -> if (ls.isNotEmpty()) zone = "rooms"
            "ok" -> m.cams.getOrNull(c)?.let { s.push(CameraScreen(it.id, it.name, false)) }
            "back" -> s.pop()
        } else {
            l = l.coerceIn(0, (ls.size - 1).coerceAtLeast(0)); val line = ls.getOrNull(l)
            i = i.coerceIn(0, ((line?.items?.size ?: 1) - 1).coerceAtLeast(0))
            when (k) {
                "left" -> if (i > 0) i--
                "right" -> if (line != null && i < line.items.size - 1) i++ else if (m.cams.isNotEmpty()) { zone = "cams"; c = c.coerceIn(0, m.cams.size - 1) }
                "up" -> if (l > 0) { l--; i = i.coerceAtMost(ls[l].items.size - 1) }
                "down" -> if (l < ls.size - 1) { l++; i = i.coerceAtMost(ls[l].items.size - 1) }
                "ok" -> line?.items?.getOrNull(i)?.let { item -> when {
                    item.toggle -> Ha.toggle(s, item)
                    item.control != null -> s.push(HaControlScreen(item.id, item.control.kind))
                    else -> s.note = if (item.off) "Unavailable" else "Shore switches lights, switches, fans and locks." } }
                "hold" -> line?.items?.getOrNull(i)?.let { item -> if (item.control != null) s.push(HaControlScreen(item.id, item.control.kind)) }
                "back" -> s.pop()
            }
        }
    }

    @Composable override fun Draw(s: Shore) = Sheet(s, "Smart home") {
        val ink = s.ink; val m = Ha.model(); val (ls, total) = lines(m)
        LaunchedEffect(Unit) { while (true) { s.bridge.haRefresh(); delay(5000) } }
        if (ls.isEmpty() && zone == "rooms" && m.cams.isNotEmpty()) zone = "cams"
        val lit = m.rooms.sumOf { it.on }
        val sub = (if (lit == 0) T("No lights on") else if (lit == 1) T("1 light on") else T("$lit lights on")) +
            m.unavailable.let { g -> if (g.isEmpty()) "" else " · " + if (g.size > 2) T("${g.size} unavailable") else g.joinToString(", ") + " " + T("unavailable") }
        Box(Modifier.at(112f, 152f)) { Txt(sub, 28f, ink.mute, 500, translate = false, modifier = Modifier.width(1200.dp)) }
        val wide = if (m.cams.isEmpty()) 1696f else 1200f
        if (ls.isEmpty()) Box(Modifier.at(112f, 260f)) {
            Txt(if (m.status == "ok") "No devices in the rooms you chose. In Home Assistant, give your devices an area." else Ha.status(s), 32f, ink.mute, maxLines = 2, modifier = Modifier.width(wide.dp)) }
        else {
            val fy = ls.getOrNull(l)?.y ?: 0f
            val shift = animated((fy - HEAD - 40f).coerceIn(0f, (total - VIEW).coerceAtLeast(0f)), s, 240)
            val pitch = (wide + 16f) / PER
            Box(Modifier.at(112f, 236f).size(wide.dp, VIEW.dp).clip(RoundedCornerShape(0.dp)).fadeEdges(shift > 1f, total - shift > VIEW + 1f, 64.dp, false, 0f)) {
                ls.forEachIndexed { n, ln ->
                    val y = ln.y - shift
                    if (y < -LINE - HEAD || y > VIEW + 20f) return@forEachIndexed
                    if (ln.first) Row(Modifier.at(0f, y - HEAD + 8f), verticalAlignment = Alignment.Bottom) {
                        Txt(ln.room.name, 30f, ink.ink, 600, translate = false)
                        if (ln.room.on > 0) Txt("  ·  " + (if (ln.room.on == 1) T("1 on") else T("${ln.room.on} on")), 26f, ink.mute, 500, translate = false)
                    }
                    ln.items.forEachIndexed { j, it -> Box(Modifier.at(j * pitch, y)) { Chip(s, it, zone == "rooms" && n == l && j == i, pitch - 16f) } }
                }
            }
        }
        if (m.cams.isNotEmpty()) {
            val cshift = animated(((c - 1) * CAM).coerceIn(0f, (m.cams.size * CAM - VIEW).coerceAtLeast(0f)), s, 240)
            Box(Modifier.at(1360f, 236f).size(448.dp, VIEW.dp).clip(RoundedCornerShape(0.dp))) {
                m.cams.forEachIndexed { n, cam -> Box(Modifier.at(0f, n * CAM - cshift)) { CamCard(s, cam, zone == "cams" && n == c) } }
            }
        }
        val held = if (zone == "rooms") ls.getOrNull(l)?.items?.getOrNull(i) else null
        Box(Modifier.at(112f, 984f)) {
            Txt(when { zone == "cams" -> "OK to watch"; held?.control != null && held.toggle -> "OK to switch · hold OK to adjust"; held?.control != null -> "OK to adjust"; held?.toggle == true -> "OK to switch"; else -> "" },
                26f, ink.mute, 500)
        }
    }

    @Composable private fun Chip(s: Shore, it: Ha.Item, focus: Boolean, w: Float) {
        val ink = s.ink
        val icon = when (it.domain) { "light" -> "light"; "climate", "sensor" -> "thermo"; "lock" -> "lock"; "camera" -> "camera"; "media_player" -> "play"; else -> "power" }
        FocusRow(s, focus, Modifier.size(w.dp, (LINE - 16f).dp).background(if (it.active) ink.lift else ink.plate, RoundedCornerShape(24.dp)), 24f, dim = it.off) { fg, mute ->
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).background(if (it.lit) Color(0xFFFFD37A) else fg.copy(alpha = .1f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon, if (it.lit) Color(0xFF2A1E08) else fg, 30.dp, 2f) }
                Box(Modifier.width(20.dp))
                Column {
                    Txt(it.name, 28f, fg, 600, translate = false, fit = true)
                    Txt(it.state, 24f, mute, 500, translate = false)
                }
            }
        }
    }

    @Composable private fun CamCard(s: Shore, cam: Ha.Cam, focus: Boolean) {
        val ink = s.ink; val f = animated(if (focus) 1f else 0f, s, 160)
        val still = cameraStill(s, cam.id, if (focus) 4000 else 15000)
        Column {
            Box(Modifier.size(448.dp, 252.dp).graphicsLayer { scaleX = 1f + .03f * f; scaleY = 1f + .03f * f }.clip(RoundedCornerShape(20.dp)).background(ink.plate)
                .border((4 * f).dp, Color.White.copy(alpha = .92f * f), RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                if (still != null) Image(still, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon("camera", ink.mute, 56.dp)
            }
            Txt(cam.name + if (cam.name != cam.room) " · " + cam.room else "", 26f, if (focus) ink.ink else ink.mute, 500, translate = false, modifier = Modifier.padding(top = 12.dp))
        }
    }

    companion object { const val PER = 4; const val HEAD = 64f; const val LINE = 128f; const val GAP = 28f; const val VIEW = 720f; const val CAM = 320f }
}

/** A camera's latest still, fetched every few seconds while shown; null until the first arrives or when the camera can't give one. */
@Composable
fun cameraStill(s: Shore, id: String, every: Long): ImageBitmap? {
    var img by remember(id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(id, every) {
        while (true) {
            val b = withContext(Dispatchers.IO) { HomeAssistant.get(s.ctx).snapshot(id) }
            b?.let { bytes -> runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()?.let { img = it } }
            delay(every)
        }
    }
    return img
}

/** A camera full screen, refreshed about once a second. From the doorbell it says so, and any key closes it. */
class CameraScreen(val id: String, val name: String, val doorbell: Boolean) : Screen() {
    override val sheet = false
    override fun key(s: Shore, k: String) { if (k == "back" || k == "ok") s.pop() }

    @Composable override fun Draw(s: Shore) {
        val still = cameraStill(s, id, 1000)
        var waited by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) { while (waited < 8) { delay(1000); waited++ } }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (still != null) Image(still, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.55f to Color.Transparent, 1f to Color(0xB0000000))))
            Column(Modifier.at(112f, 860f)) {
                if (doorbell) Txt("Someone’s at the door", 28f, Color(0xFFFFD37A), 600)
                Txt(name, 56f, Color.White, 500, spacing = -1.4f, translate = false, shadow = true)
                if (still == null) Txt(if (waited >= 8) "The camera is unavailable" else "Connecting…", 28f, Color(0xC0FFFFFF), 500)
            }
            Row(Modifier.at(1540f, 952f), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(Color(0x33FFFFFF), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 4.dp)) { Txt("OK", 22f, Color.White, 600) }
                Box(Modifier.width(12.dp)); Txt("Close", 26f, Color.White, 500)
            }
        }
    }
}

/** A long OK on a light or thermostat: brightness and colour, or target and mode. */
class HaControlScreen(val id: String, val kind: String) : Screen() {
    var zone by mutableStateOf("")
    var sw by mutableIntStateOf(-1)
    var md by mutableIntStateOf(-1)

    private fun rows(c: Ha.Ctl) = if (c.kind == "light") listOf("power", "bright") + (if (c.color || c.temp) listOf("color") else emptyList())
        else (if (c.target != null || c.lo != null && c.hi != null) listOf("target") else emptyList()) + (if (c.modes.isNotEmpty()) listOf("modes") else emptyList())

    /** Swatches a light offers: whites within its range, then colours. (label, colour, data, guess) */
    private fun swatches(c: Ha.Ctl): List<Triple<String, Color, Pair<JSONObject, JSONObject>>> {
        val out = mutableListOf<Triple<String, Color, Pair<JSONObject, JSONObject>>>(); val ks = mutableSetOf<Int>()
        if (c.temp) Ha.WHITES.forEach { (n, k0, col) -> val k = k0.coerceIn(c.kmin, c.kmax)
            if (ks.add(k)) out += Triple(n, col, JSONObject().put("color_temp_kelvin", k) to JSONObject().put("mode", "color_temp").put("k", k).put("s", "on")) }
        if (c.color) Ha.HUES.forEach { (n, h) -> out += Triple(n, Color.hsl(h.toFloat(), .92f, .6f),
            JSONObject().put("hs_color", JSONArray(listOf(h, 90))) to JSONObject().put("mode", "hs").put("hs", JSONArray(listOf(h, 90))).put("s", "on")) }
        return out
    }
    private fun current(c: Ha.Ctl): Int {
        var best = -1; var gap = Double.MAX_VALUE
        swatches(c).forEachIndexed { n, w -> val d = w.third.first
            val g = if (d.has("color_temp_kelvin")) (if (c.mode == "color_temp" && c.k != null) abs(c.k - d.getInt("color_temp_kelvin")) / 40.0 else Double.MAX_VALUE)
                else if (c.hs != null && c.hs.second > 25 && c.mode != "color_temp") { val h = d.getJSONArray("hs_color").getInt(0); minOf(abs(c.hs.first - h), 360 - abs(c.hs.first - h)) } else Double.MAX_VALUE
            if (g < gap) { gap = g; best = n } }
        return best
    }

    override fun key(s: Shore, k: String) {
        val item = Ha.find(id); val c = item?.control
        if (k == "back" || c == null || c.kind != kind) { s.pop(); return }
        val rows = rows(c); if (zone !in rows) zone = rows.firstOrNull() ?: ""
        val r = rows.indexOf(zone)
        if (k != "ok") s.note = null
        when {
            k == "up" -> if (r > 0) zone = rows[r - 1]
            k == "down" -> if (r < rows.size - 1) zone = rows[r + 1]
            zone == "power" -> if (k == "ok") Ha.toggle(s, item)
            zone == "bright" -> if (k == "left" || k == "right") {
                val v0 = if (c.on && c.b != null) c.b else 0
                val v = if (k == "right") minOf(100, v0 / 10 * 10 + 10) else maxOf(1, (v0 + 9) / 10 * 10 - 10)
                Ha.set(s, id, "turn_on", JSONObject().put("brightness_pct", v), JSONObject().put("s", "on").put("b", v))
            }
            zone == "target" -> if (k == "left" || k == "right") {
                if (c.target == null) { s.note = "Set the range in Home Assistant"; return }
                val v = (Math.round((c.target + (if (k == "right") 1 else -1) * c.step) / c.step) * c.step).coerceIn(c.min, c.max).let { Math.round(it * 10) / 10.0 }
                if (v != c.target) Ha.set(s, id, "set_temperature", JSONObject().put("temperature", v), JSONObject().put("tt", v))
            }
            zone == "color" -> { val list = swatches(c); if (sw < 0) sw = current(c).coerceAtLeast(0)
                when (k) { "left" -> if (sw > 0) sw--; "right" -> if (sw < list.size - 1) sw++
                    "ok" -> list.getOrNull(sw)?.let { Ha.set(s, id, "turn_on", it.third.first, it.third.second) } } }
            zone == "modes" -> { if (md < 0) md = c.modes.indexOf(c.mode).coerceAtLeast(0)
                when (k) { "left" -> if (md > 0) md--; "right" -> if (md < c.modes.size - 1) md++
                    "ok" -> c.modes.getOrNull(md)?.let { Ha.set(s, id, "set_hvac_mode", JSONObject().put("hvac_mode", it), JSONObject().put("s", it)) } } }
        }
    }

    @Composable override fun Draw(s: Shore) {
        val item = Ha.find(id); val c = item?.control
        if (item == null || c == null || c.kind != kind) { LaunchedEffect(Unit) { if (s.stack.lastOrNull() === this@HaControlScreen) s.pop() }; return }
        val rows = rows(c); if (zone !in rows) zone = rows.firstOrNull() ?: ""
        if (sw < 0) sw = current(c).coerceAtLeast(0); if (md < 0) md = c.modes.indexOf(c.mode).coerceAtLeast(0)
        Sheet(s, item.name, item.room) {
            val ink = s.ink
            run { // the light's colour and brightness, or what the thermostat is doing, as a glow
                val light = c.kind == "light"
                val lit = if (light) c.on else c.action in setOf("heating", "cooling", "preheating", "drying", "fan")
                val col = when { !lit -> ink.line; !light -> if (c.action == "cooling") Color(0xFF8EC5FF) else Color(0xFFFFB074)
                    c.mode == "color_temp" && c.k != null -> Ha.WHITES.minBy { abs(it.second - c.k) }.third
                    c.hs != null -> Color.hsl(c.hs.first.toFloat(), (c.hs.second / 100).toFloat().coerceIn(0f, 1f), .6f); else -> Color(0xFFFFD37A) }
                val glow = animated(if (!lit) 0f else if (light) .35f + .65f * ((c.b ?: 100) / 100f) else .8f, s, 300)
                Box(Modifier.at(1300f, 220f).size(520.dp).background(Brush.radialGradient(listOf(col.copy(alpha = .55f * glow), Color.Transparent)), CircleShape))
                Box(Modifier.at(1460f, 380f).size(200.dp).background(if (lit) col else ink.plate, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(if (light) "light" else "thermo", if (lit) Color(0xFF2A1E08) else ink.mute, 88.dp, 1.8f) }
            }
            Column(Modifier.at(140f, 260f).width(1100.dp), verticalArrangement = Arrangement.spacedBy(40.dp)) {
                if (c.kind == "light") {
                    FocusRow(s, zone == "power", Modifier.fillMaxWidth().height(96.dp), 24f) { fg, mute ->
                        Row(Modifier.fillMaxSize().padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt("Light", 34f, fg, 500); Box(Modifier.weight(1f)); Txt(if (c.on) Ha.TT("On (light)") else Ha.TT("Off (light)"), 30f, mute, 500, translate = false)
                            Box(Modifier.width(20.dp)); Tick(s, c.on, fg) } }
                    Block(s, "Brightness", if (c.on && c.b != null) "${c.b}%" else Ha.TT("Off (light)"), zone == "bright") {
                        val pct = animated(if (c.on) (c.b ?: 100) / 100f else 0f, s, 200)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon("left", if (zone == "bright") ink.ink else ink.faint, 32.dp, 2.2f); Box(Modifier.width(20.dp))
                            Box(Modifier.width(980.dp).height(20.dp).clip(RoundedCornerShape(10.dp)).background(ink.line)) {
                                Box(Modifier.fillMaxSize().graphicsLayer { scaleX = pct; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, .5f) }.background(Color(0xFFFFD37A))) }
                            Box(Modifier.width(20.dp)); Icon("right", if (zone == "bright") ink.ink else ink.faint, 32.dp, 2.2f) }
                    }
                    if ("color" in rows) { val list = swatches(c)
                        Block(s, "Colour", list.getOrNull(sw)?.first?.let { T(it) } ?: "", zone == "color") {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { list.forEachIndexed { n, w ->
                                val f = animated(if (zone == "color" && n == sw) 1f else 0f, s, 140)
                                Box(Modifier.size(72.dp).graphicsLayer { scaleX = 1f + .12f * f; scaleY = 1f + .12f * f }.border((4 * f).dp, ink.ink.copy(alpha = f), CircleShape).padding(8.dp).background(w.second, CircleShape))
                            } }
                        } }
                } else {
                    if ("target" in rows) Block(s, "Target temperature", "", zone == "target") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(80.dp).background(ink.plate, CircleShape), contentAlignment = Alignment.Center) { Icon("minus", ink.ink, 36.dp, 2.2f) }
                            Box(Modifier.width(320.dp), contentAlignment = Alignment.Center) {
                                Txt(if (c.target != null) Ha.degrees(c.target) else Ha.degrees(c.lo) + " – " + Ha.degrees(c.hi), 96f, ink.ink, 300, spacing = -3f, translate = false) }
                            Box(Modifier.size(80.dp).background(ink.plate, CircleShape), contentAlignment = Alignment.Center) { Icon("plus", ink.ink, 36.dp, 2.2f) }
                        }
                        Txt(listOfNotNull(c.now?.let { T("Now") + " " + Ha.degrees(it) }, Ha.ACTIONS[c.action]?.let { T(it) }).joinToString(" · "), 28f, ink.mute, 500, translate = false)
                    }
                    if ("modes" in rows) Block(s, "Mode", "", zone == "modes") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { c.modes.forEachIndexed { n, mode ->
                            val focus = zone == "modes" && n == md; val chosen = mode == c.mode
                            Box(Modifier.clip(RoundedCornerShape(40.dp)).background(if (focus) ink.solid else if (chosen) ink.lift else ink.plate).padding(horizontal = 28.dp, vertical = 16.dp)) {
                                Txt(Ha.MODES[mode] ?: mode.replace('_', ' ').replaceFirstChar { it.uppercase() }, 28f, if (focus) ink.solidInk else ink.ink, if (chosen) 600 else 500) }
                        } }
                    }
                }
            }
        }
    }

    @Composable private fun Block(s: Shore, label: String, value: String, focus: Boolean, content: @Composable () -> Unit) {
        val ink = s.ink
        Column(Modifier.alpha(if (focus) 1f else .72f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.width(1100.dp)) { Txt(label, 30f, if (focus) ink.ink else ink.mute, 600); Box(Modifier.weight(1f)); Txt(value, 30f, ink.mute, 500, translate = false) }
            content()
        }
    }
}
