package app.cleanframe.tv

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

private class Row1(val id: String, val label: String, val value: String)
private class Group(val head: String, val rows: List<Row1>)

/** The overview: two columns of groups; each row opens its page. */
class SettingsScreen : Screen() {
    var col by mutableIntStateOf(0)
    var i by mutableIntStateOf(0)

    private fun columns(s: Shore): List<List<Group>> {
        val n = s.home.size
        val music = listOfNotNull(if (s.on("cplaying")) "Now playing" else null, if (s.on("cart")) "Album art" else null)
        val hidden = s.inputs.count { it.id in s.hidein }
        return listOf(
            listOf(
                Group("Look", listOf(
                    Row1("themes", "Themes", Themes.ALL.firstOrNull { it.first == Themes.current(s) }?.second ?: "Your own"),
                    Row1("background", "Wallpaper", if (s.photo) s.wallOf().name else Axes.VALUE_NAMES[s.v("bg")] ?: ""),
                    Row1("layout", "Home screen", if (s.shelf && s.v("layout") == "dock") "Shelf" else Axes.VALUE_NAMES[s.v("layout")] ?: ""),
                    Row1("editor", "Apps on Home", if (n == 1) "1 app" else "$n apps"),
                    Row1("focus", "Style", T(Axes.VALUE_NAMES[s.v("focus")] ?: "") + if (s.materialApplies()) ", " + T(Axes.VALUE_NAMES[s.v("material")] ?: "") else ""),
                    Row1("typography", "Text", Fonts.names[s.v("font")] ?: ""))),
                Group("When you’re away", listOf(
                    Row1("display", "Night", when (s.v("night")) { "off" -> "Off"; "always" -> "Always dimmed"; else -> T("Dimmed " + (Axes.VALUE_NAMES[s.v("nhours")] ?: "")) }),
                    Row1("screensaver", "Screensaver", Axes.valueName("saver", s.v("saver"))),
                    Row1("sleep", "Sleep timer", Sleep.left(s.ctx))))),
            listOf(
                Group("Clock and info", listOf(
                    Row1("clock", "Clock", T(Axes.VALUE_NAMES[s.v("cformat")] ?: "") + ", " + T(Axes.VALUE_NAMES[s.v("csize")] ?: "")),
                    Row1("weather", "Weather", if (!s.on("cweather")) "Off" else T("On") + ", " + Axes.VALUE_NAMES[s.v("wunit")]),
                    Row1("music", "Music", if (music.isEmpty()) "Off" else music.joinToString(", ") { T(it) }),
                    Row1("news", "News", if (!s.on("cnews")) "Off" else Axes.valueName("nsrc", s.v("nsrc"))))),
                Group("Shore", listOfNotNull(
                    Row1("inputs", "Inputs", if (hidden > 0) "$hidden hidden" else Axes.VALUE_NAMES[s.v("inputs")] ?: ""),
                    if (s.phone != null) Row1("phone", "Phone", if (phoneOn(s)) "On" else "Off") else null,
                    Row1("performance", "Performance", if (s.v("perf") == "auto") T("Auto") + ", " + T(Axes.VALUE_NAMES[s.tier] ?: "") else Axes.VALUE_NAMES[s.v("perf")] ?: ""),
                    Row1("addons", "Add-ons", listOfNotNull(if (s.on("aha")) "Home Assistant" else null, if (s.on("aad")) "Pi-hole" else null).joinToString(", ").ifEmpty { "Off" }),
                    Row1("tv", "TV", "Home and TV settings")))))
    }

    override fun key(s: Shore, k: String) {
        val cols = columns(s).map { g -> g.flatMap { it.rows } }
        i = i.coerceIn(0, cols[col].size - 1)
        when (k) {
            "up" -> if (i > 0) i--
            "down" -> if (i < cols[col].size - 1) i++
            "left" -> if (col > 0) { col = 0; i = i.coerceAtMost(cols[0].size - 1) }
            "right" -> if (col < 1) { col = 1; i = i.coerceAtMost(cols[1].size - 1) }
            "back" -> s.pop()
            "ok" -> open(s, cols[col][i].id)
        }
    }

    @Composable override fun Draw(s: Shore) = Sheet(s, "Settings") {
        val ink = s.ink
        columns(s).forEachIndexed { c, groups ->
            var n = 0
            Column(Modifier.at(112f + c * 872f, 196f).width(824.dp)) {
                groups.forEachIndexed { gi, g ->
                    if (gi > 0) Box(Modifier.height(18.dp))  // nine rows must end above the OK hint at y 968
                    Box(Modifier.height(46.dp).padding(start = 28.dp)) { Txt(g.head, 26f, ink.mute, 500, spacing = .2f, lineHeight = 36f) }
                    g.rows.forEachIndexed { ri, r ->
                        val here = n
                        if (ri > 0) Box(Modifier.height(6.dp))
                        FocusRow(s, col == c && i == here, Modifier.size(824.dp, 66.dp)) { fg, mute ->
                            Row(Modifier.fillMaxSize().padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                                Txt(r.label, 38f, fg, 500, spacing = -.6f, lineHeight = 46f)
                                Txt(r.value, 28f, mute, 500, lineHeight = 36f, modifier = Modifier.weight(1f).padding(start = 32.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                            }
                        }
                        n++
                    }
                }
            }
        }
        Box(Modifier.at(140f, 968f)) { OkHint(s, "Open selected group") }
    }

    companion object {
        fun open(s: Shore, id: String) = if (id == "editor") s.push(EditorScreen()) else s.push(DetailScreen(id))
        fun phoneOn(s: Shore) = runCatching { JSONObject(s.bridge.phoneInfo()).optBoolean("enabled") }.getOrDefault(false)
    }
}

/** One Settings page: sections of choices on the left, Home's preview on the right. */
class DetailScreen(val group: String, val app: String = "", val part: String = "") : Screen() {
    private val pager = Pager()
    private val previewHome = HomeScreen()

    private val titles = mapOf("background" to "Wallpaper", "layout" to "Home screen", "themes" to "Themes", "icons" to "App icons", "iconapps" to "Per app", "appicon" to "Icon",
        "iconpack" to "Icon pack", "inputs" to "Inputs", "input" to "Input", "inputname" to "Name", "fonts" to "Font", "typography" to "Text",
        "clock" to "Clock", "weather" to "Weather", "music" to "Music", "musicview" to "Music view", "news" to "News", "display" to "Night",
        "screensaver" to "Screensaver", "saverlook" to "Arrangement and clock", "focus" to "Style", "performance" to "Performance",
        "rotation" to "Rotation", "online" to "Sources", "lock" to "Parental lock", "lockapps" to "Locked apps", "addons" to "Add-ons",
        "phone" to "Phone", "tv" to "TV", "updates" to "Shore updates", "adblock" to "Pi-hole and AdGuard", "ha" to "Home Assistant", "hadoor" to "Doorbell", "hadoorcam" to "Camera to show",
        "screentime" to "Screen time", "health" to "Setup and health", "remote" to "Remote buttons", "remoteapp" to "App",
        "unsplash" to "Unsplash themes", "animated" to "Animated wallpapers", "sleep" to "Sleep timer", "kids" to "Kids mode",
        "themeday" to "Day theme", "themenight" to "Night theme")
    private val crumbs = mapOf("kids" to "Parental lock", "themeday" to "Themes", "themenight" to "Themes", "icons" to "Home screen", "iconapps" to "App icons", "appicon" to "Per app", "iconpack" to "App icons", "input" to "Inputs",
        "inputname" to "Input", "fonts" to "Text", "musicview" to "Music", "saverlook" to "Screensaver", "rotation" to "Wallpaper", "online" to "Wallpaper",
        "lockapps" to "Parental lock", "lock" to "TV", "updates" to "TV", "addons" to "Performance", "ha" to "Add-ons", "hadoor" to "Home Assistant", "hadoorcam" to "Home Assistant", "adblock" to "Add-ons",
        "screentime" to "Parental lock", "screenapp" to "Screen time", "health" to "TV", "remote" to "TV", "remotepick" to "Remote buttons",
        "todpart" to "Rotation", "unsplash" to "Sources", "animated" to "Sources")
    private val preview = setOf("background", "layout", "themes", "icons", "iconapps", "appicon", "iconpack", "inputs", "fonts", "typography", "clock",
        "weather", "music", "news", "display", "focus", "rotation")

    override fun key(s: Shore, k: String) {
        if (k == "back") { s.pop(); return }
        pager.key(s, sections(s), k)
    }

    @Composable override fun Draw(s: Shore) {
        s.poke; val secs = sections(s); val wide = group !in preview && group != "phone"
        val title = when (group) {
            "appicon", "input", "screenapp" -> s.app(app)?.let(s::nameOf) ?: T(titles[group] ?: group)
            "remotepick" -> T(buttonName(part))
            "remoteapp" -> T("App")
            "todpart" -> T(PARTS.firstOrNull { it.first == part }?.second ?: "")
            else -> T(titles[group] ?: group)
        }
        Sheet(s, title, if (group == "remoteapp") T(buttonName(part)) else T(crumbs[group] ?: "Settings")) {
            pager.Draw(s, secs, 140f, 244f, if (wide) 1000f else 640f, 700f)
            if (group == "phone") PhoneCode(s)
            else if (!wide) Box(Modifier.at(858f, 244f).size(922.dp, 519.dp).clip(RoundedCornerShape(24.dp))) {
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(1920.dp, 1080.dp).graphicsLayer { scaleX = 922f / 1920f; scaleY = 922f / 1920f; transformOrigin = TransformOrigin(0f, 0f) }) {
                    HomeView(s, previewHome, preview = true)
                }
            }
        }
    }

    /** The pairing code beside the Phone page, with the address for phones without a camera. */
    @Composable private fun PhoneCode(s: Shore) {
        s.poke
        val p = runCatching { JSONObject(s.bridge.phoneInfo()) }.getOrDefault(JSONObject())
        if (!p.optBoolean("enabled")) return
        val url = p.optString("url"); val ink = s.ink
        val qr = remember(url) { runCatching { val d = s.bridge.phoneQr().substringAfter("base64,", ""); val b = android.util.Base64.decode(d, 0)
            android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull() }
        Column(Modifier.at(940f, 244f).width(760.dp)) {
            if (qr != null && url.isNotEmpty()) Box(Modifier.size(360.dp).background(androidx.compose.ui.graphics.Color.White, RoundedCornerShape(28.dp)).padding(24.dp)) {
                androidx.compose.foundation.Image(qr, null, Modifier.fillMaxSize(), filterQuality = androidx.compose.ui.graphics.FilterQuality.None) }
            Box(Modifier.height(36.dp))
            Txt(if (url.isNotEmpty()) "Point your phone’s camera at the code, then tap Install app to keep Shore Companion on your phone. Without internet, open this address instead:"
                else "Connect the TV to your Wi-Fi to use the companion.", 28f, ink.mute, 500, lineHeight = 40f, maxLines = 4, modifier = Modifier.width(760.dp))
            if (url.isNotEmpty()) Txt(url, 32f, ink.ink, 600, translate = false, modifier = Modifier.padding(top = 16.dp))
        }
    }

    private fun flat(s: Shore) = !s.photo
    private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

    fun sections(s: Shore): List<Section> {
        val flat = flat(s)
        return when (group) {
            "background" -> listOf(Section("Background type", options(s, "bg", listOf("photo", "light", "dark")), true, if (flat) "Choose Photo for wallpapers, sources and motion." else "")) +
                if (flat) emptyList() else listOf(
                    Section("Photo", listOfNotNull(
                        Item(s.wallOf().name, thumb = s.wallOf(), more = true, act = { it.push(GalleryScreen()) }),
                        if (s.online != null) Item("Sources", s.source.split(",").size.let { n -> count(n, "source", "sources") }, act = { it.push(DetailScreen("online")) }) else null,
                        Item("Rotation", T(MODES.firstOrNull { it.first == s.mode }?.second ?: ""), act = { it.push(DetailScreen("rotation")) }))),
                    Section("Background motion", options(s, "motion", listOf("still", "drift")), true),
                    Section("", options(s, "ncalm", listOf("on"), s.v("night") == "off"), reason = if (s.v("night") == "off") "Needs Night mode." else ""))
            "themes" -> listOf(Section("", Themes.ALL.map { (id, name, _) ->
                Item(name, Themes.NOTES[id] ?: "", tick = true, radio = true, applied = Themes.current(s) == id, act = { sh -> Themes.apply(sh, id) })
            }, reason = "A theme changes the layout, background, text and controls. You can change any of them afterwards."),
                Section("Community", Community.list.map { t ->
                    Item(t.name, listOf(if (t.author.isEmpty()) "" else T("by ${t.author}"), t.note).filter { it.isNotEmpty() }.joinToString(" · "),
                        tick = true, radio = true, applied = Community.applied(s, t), act = { sh -> Community.apply(sh, t) })
                } + listOfNotNull(
                    if (Community.state == "error") Item("Try again", act = { sh -> Community.load(sh, true) }) else null,
                    Item("Share this look", "A code for your phone", more = true, act = { sh -> shareLook(sh) })),
                    reason = when (Community.state) { "loading" -> "Loading themes from the Shore repository…"; "error" -> "Couldn’t load community themes."
                        else -> "Themes people made and shared. Shore keeps only Look settings from them." }).also { s.post { Community.load(s) } },
                Section("By time of day", listOf(
                    Item("Day", Themes.ALL.firstOrNull { it.first == ThemeClock.day(s) }?.second ?: "Off", act = { it.push(DetailScreen("themeday")) }),
                    Item("Night", Themes.ALL.firstOrNull { it.first == ThemeClock.night(s) }?.second ?: "Off", act = { it.push(DetailScreen("themenight")) })),
                    reason = T("Pick both and Shore switches between them at the Night hours:") + " " + (Axes.VALUE_NAMES[s.v("nhours")] ?: s.v("nhours"))),
                Section("Profile", listOfNotNull(
                    Item("Name", s.profile.ifEmpty { T("None") }, more = true, act = { sh -> (sh.ctx as? HomeActivity)?.chooseAccount() }),
                    if (s.profile.isNotEmpty()) Item("Show no name", act = { sh -> sh.pickProfile("") }) else null),
                    reason = "Console and Stage show it. Pick a Google account on this TV; only the part before @ is kept."))
            "themeday", "themenight" -> { val which = if (group == "themeday") "themeDay" else "themeNight"; val cur = if (which == "themeDay") ThemeClock.day(s) else ThemeClock.night(s)
                listOf(Section("", listOf(Item("Off", tick = true, radio = true, applied = cur.isEmpty(), act = { sh -> ThemeClock.pick(sh, which, ""); sh.poke++ })) +
                    Themes.ALL.map { (id, name, _) -> Item(name, tick = true, radio = true, applied = cur == id, act = { sh -> ThemeClock.pick(sh, which, id); sh.poke++ }) })) }
            "sleep" -> { s.poke; val on = Sleep.at(s.ctx) > 0
                listOf(Section("", listOf(Item("Off", tick = true, radio = true, applied = !on, act = { sh -> Sleep.set(sh.ctx, 0); sh.poke++ })) +
                    Sleep.MINUTES.split(",").map { m -> Item(if (m.toInt() >= 60) T("${m.toInt() / 60} hr") + if (m.toInt() % 60 > 0) " ${m.toInt() % 60} min" else "" else T("$m min"),
                        act = { sh -> Sleep.set(sh.ctx, m.toInt()); sh.note = Sleep.left(sh.ctx); sh.poke++ }) },
                    reason = if (on) Sleep.left(s.ctx) else "The TV switches off when the Shore Home button is on in Accessibility; otherwise Shore pauses what’s playing and shows the screensaver. Hold OK on the Screensaver button on Home to get here.")) }
            "kids" -> { val pin = s.lock.pin.isNotEmpty()
                listOf(Section("", listOf(Item("Kids mode", if (s.kids) "On" else "Off", tick = true, applied = s.kids, disabled = !pin,
                    act = { sh -> if (sh.kids) sh.push(PinScreen("Kids mode") { Kids.set(sh, false) }) else Kids.set(sh, true) })),
                    reason = if (pin) "Home shows only the apps below, without All apps. Settings and turning it off need the PIN." else "Choose a PIN first."),
                    Section("Apps for kids", s.home.flatMap { s.folders[it]?.apps ?: listOf(it) }.mapNotNull { s.app(it) }.filter { !it.input }.map { a ->
                        Item(s.nameOf(a), tick = true, applied = a.id in s.kidsApps, app = a, act = { sh -> Kids.toggleApp(sh, a.id) }) })) }
            "layout" -> listOf(
                Section("Layout", listOf(
                    Item("List", tick = true, radio = true, applied = s.v("layout") == "list", act = { it.set("layout", "list") }),
                    Item("Dock", tick = true, radio = true, applied = s.v("layout") == "dock" && !s.shelf, act = { it.set("layout", "dock") }),
                    Item("Console", tick = true, radio = true, applied = s.v("layout") == "console", act = { it.set("layout", "console") }),
                    Item("Stage", tick = true, radio = true, applied = s.v("layout") == "stage", act = { it.set("layout", "stage") }),
                    Item("Shelf", tick = true, radio = true, applied = s.shelf && s.v("layout") == "dock", act = { it.set("layout", "shelf") })), true),
                Section("App display", options(s, "apps", listOf("text", "icons", "both")), true),
                Section("Home controls", options(s, "controls", listOf("text", "icons", "both")), true),
                Section("", listOf(
                    choice(s, "cwatch", "on", s.v("layout") == "list",
                        desc = if (s.v("layout") == "list") "Dock or Shelf" else if (s.on("cwatch") && !Info.watchAllowed) "OK to allow" else "",
                        act = { if (!Info.watchAllowed && it.v("layout") != "list") { if (!it.on("cwatch")) it.toggle("cwatch"); it.bridge.watchNextAllow() } else it.toggle("cwatch") }),
                    choice(s, "crecent", "on", s.v("layout") != "dock" || s.shelf, desc = if (s.v("layout") != "dock" || s.shelf) "Dock only" else "Apps you opened lately, after Home’s"),
                    Item("App icons", Axes.VALUE_NAMES[s.v("istyle")] ?: "", act = { it.push(DetailScreen("icons")) }))))
            "icons" -> listOf(
                Section("Icon style", options(s, "istyle", listOf("shore", "original", "mono"), s.v("apps") == "text"), true,
                    when { s.v("apps") == "text" -> "Choose Icons or Both in App display to show icons."; s.v("istyle") == "shore" -> "Shore’s own single-colour logos where it has one, the app’s icon otherwise."; s.v("istyle") == "mono" -> "Every icon in one colour."; else -> "" }),
                Section("Icon size", options(s, "isize", listOf("small", "default", "large"), s.v("layout") != "dock" || s.v("apps") == "text"), true),
                Section("Icon pack", listOf(Item(packs(s).firstOrNull { it.first == s.ipack }?.second ?: "None", if (packs(s).isEmpty()) "None installed" else "", act = { it.push(DetailScreen("iconpack")) }))),
                Section("", listOf(Item("Per app", if (s.iconFor.isEmpty()) "Automatic" else count(s.iconFor.size, "app chosen", "apps chosen"), act = { it.push(DetailScreen("iconapps")) }))))
            "iconapps" -> listOf(Section("", s.home.mapNotNull { s.app(it) }.filter { !it.input }.map { a ->
                Item(s.nameOf(a), iconName(s, a.id), app = a, act = { it.push(DetailScreen("appicon", a.id)) }) }, reason = "Long OK on an app on Home opens this too."))
            "appicon" -> {
                val a = s.app(app) ?: return emptyList(); val cur = s.iconFor[a.id] ?: "auto"
                fun pick(v: String): (Shore) -> Unit = { sh -> sh.iconFor = if (v == "auto") sh.iconFor - a.id else sh.iconFor + (a.id to v); sh.save() }
                listOf(Section("", listOfNotNull(
                    Item("Automatic", "Follows the icon style", tick = true, radio = true, applied = cur == "auto", act = pick("auto")),
                    if (Catalog.PKG_RE.matches(a.pkg)) Item("App’s own icon", tick = true, radio = true, applied = cur == "own", act = pick("own")) else null,
                    if (Catalog.PKG_RE.matches(a.pkg)) Item("One colour", tick = true, radio = true, applied = cur == "mono", act = pick("mono")) else null)),
                    Section("Shore icons", Catalog.MARKS.map { m -> Item(Catalog.BRAND_NAMES[m] ?: m.replaceFirstChar { it.uppercase() }, tick = true, radio = true, applied = cur == "mark:$m", mark = m, act = pick("mark:$m")) }))
            }
            "iconpack" -> listOf(Section("", listOf(Item("None", tick = true, radio = true, applied = s.ipack.isEmpty(), act = { it.ipack = ""; it.save() })) +
                packs(s).map { (id, name) -> Item(name, tick = true, radio = true, applied = s.ipack == id, act = { it.ipack = id; it.save() }) },
                reason = if (packs(s).isNotEmpty()) "Apps the pack doesn’t draw keep the icon style you chose." else "Install an icon pack, for example one made for Projectivy Launcher, and it appears here."))
            "inputs" -> listOf(
                Section("Place inputs", options(s, "inputs", listOf("front", "row"), s.v("layout") == "list") + options(s, "iask", listOf("on")), true,
                    if (s.v("layout") == "list") "Own row needs the Dock layout." else ""),
                Section("Your inputs", s.inputs.map { i -> Item(s.nameOf(i), if (i.id in s.hidein) "Hidden" else if (i.state == 0) "On" else "Off", app = i, act = { it.push(DetailScreen("input", i.id)) }) },
                    reason = if (s.inputs.isNotEmpty()) "Only devices that are switched on appear on Home." else "No HDMI inputs found."),
                Section("Opens inputs with", run {
                    val apps = runCatching { org.json.JSONArray(s.bridge.inputApps()) }.getOrNull() ?: org.json.JSONArray()
                    val cur = s.bridge.inputApp()
                    fun pick(c: String) = { sh: Shore -> sh.bridge.setInputApp(c); sh.poke++; Unit }
                    listOf(Item("TV default", tick = true, radio = true, applied = cur.isEmpty(), act = pick(""))) +
                        (0 until apps.length()).map { apps.getJSONObject(it) }.map { o -> Item(o.optString("name"), o.optString("id"), tick = true, radio = true, applied = cur == o.optString("id"), act = pick(o.optString("id"))) }
                }, reason = "If an input shows an error, try another app here."))
            "input" -> {
                val a = s.app(app) ?: return emptyList()
                listOf(Section("", listOf(
                    Item("Show on Home", tick = true, applied = a.id !in s.hidein, act = { it.hidein = if (a.id in it.hidein) it.hidein - a.id else it.hidein + a.id; it.save() }),
                    Item("Name", s.nameOf(a), act = { it.push(DetailScreen("inputname", a.id)) }),
                    Item("Icon", iconName(s, a.id), app = a, act = { it.push(DetailScreen("appicon", a.id)) }))))
            }
            "inputname" -> {
                val a = s.app(app) ?: return emptyList(); val cur = s.nameFor[a.id] ?: ""
                listOf(Section("", listOf(Item("Name from the device", a.name, tick = true, radio = true, applied = cur.isEmpty(), act = { it.nameFor = it.nameFor - a.id; it.save() })) +
                    INPUT_NAMES.map { n -> Item(n, tick = true, radio = true, applied = cur == n, act = { it.nameFor = it.nameFor + (a.id to n); it.save() }) },
                    reason = "Type any name in the phone companion, under Inputs."))
            }
            "fonts" -> listOf(Section("", s.fonts.map { choice(s, "font", it) }))
            "typography" -> listOf(
                Section("Font", listOf(Item(Fonts.names[s.v("font")] ?: "", more = true, act = { it.push(DetailScreen("fonts")) }))),
                Section("Text weight", options(s, "tweight", listOf("auto", "light", "regular", "bold")), true),
                Section("App name size", options(s, "tsize", listOf("small", "default", "large")), true))
            "clock" -> listOf(
                Section("Format", options(s, "cformat", listOf("12", "24")) + options(s, "cdate", listOf("on")) + options(s, "csec", listOf("on")), true),
                Section("Clock size", options(s, "csize", listOf("small", "medium", "large", "huge")), true),
                Section("Clock weight", options(s, "cweight", listOf("auto", "thin", "light", "bold")), true),
                Section("Clock position", options(s, "cpos", listOf("left", "center"), s.v("layout") == "list"), true, if (s.v("layout") == "list") "Centred needs the Dock layout." else ""),
                Section("", listOf(choice(s, "ccal", "on")), reason = if (s.phone?.calendar().isNullOrEmpty()) "Add your calendar’s iCal address in the phone companion." else "Your next event from the calendar address set on your phone."))
            "weather" -> listOf(
                Section("", listOf(choice(s, "cweather", "on", label = "Show the weather")), reason = if (s.phone != null) "Weather by Open-Meteo. Set your place in the phone companion." else "Weather by Open-Meteo."),
                Section("Temperature", options(s, "wunit", listOf("c", "f"), !s.on("cweather")), true),
                Section("Details", options(s, "wicon", listOf("on"), !s.on("cweather")) + options(s, "wfx", listOf("on"), !s.on("cweather") || flat), true))
            "music" -> listOf(Section("Under the clock", options(s, "cplaying", listOf("on")) + options(s, "cwave", listOf("on"), !s.on("cplaying")), true)) +
                (if (s.on("cplaying") && !Info.playing.optBoolean("access", true)) listOf(Section("", listOf(Item("Notification access", more = true, act = { it.bridge.nowPlayingSettings() })))) else emptyList()) +
                listOf(
                    Section("While music plays", listOf(choice(s, "cart", "on", flat, "Album art as background")) + options(s, "clook", listOf("on"), flat || !s.on("cart")),
                        reason = if (flat) "Album art needs a Photo background." else if (s.on("clook")) "Sends only the artist, title and album." else "Uses only the cover the music app provides."),
                    Section("Album art dimming", options(s, "npdim", listOf("none", "soft", "strong"), flat || !s.on("cart")), true),
                    Section("", listOf(Item("Music view", listOfNotNull(if (s.on("plyric")) "Lyrics" else null, if (s.on("pbeat")) "Beat pulse" else null).joinToString(", ") { T(it) }.ifEmpty { "Off" }, act = { it.push(DetailScreen("musicview")) }))))
            // As the musicview page in main.js: Translate lyrics and Beat pulse too. Beat pulse asks Android for the audio permission.
            "musicview" -> listOf(Section("", options(s, "plyric", listOf("on")) + options(s, "pword", listOf("on"), !s.on("plyric")) + options(s, "ptrans", listOf("on"), !s.on("plyric")) +
                listOf(choice(s, "pbeat", "on", act = { sh -> sh.toggle("pbeat"); if (sh.on("pbeat") && !Beat.allowed(sh.ctx)) sh.bridge.beatAllow() })) + options(s, "pqueue", listOf("on")),
                reason = if (s.on("pbeat")) "The pulse follows the TV’s sound, never the microphone. Android still calls this permission recording audio."
                    else if (s.on("ptrans") && s.on("plyric")) "Synced lyrics are sent to Google Translate, line by line, into the TV’s language."
                    else "Lyrics come from LRCLIB. Only the artist, title, album and length are sent."))
            "news" -> listOf(
                Section("", listOf(choice(s, "cnews", "on", label = "Headlines under the clock"))),
                Section("Source", options(s, "nsrc", (Axes.VALUES["nsrc"] ?: emptyList()).filter { it != "phone" || s.phone != null }, !s.on("cnews"))))
            "display" -> listOf(
                Section("Night mode", options(s, "night", listOf("off", "scheduled", "always")), true),
                Section("Night hours", options(s, "nhours", listOf("21-7", "22-6", "23-7"), s.v("night") != "scheduled"), true),
                Section("Night dimming", options(s, "ndim", listOf("soft", "medium", "strong"), s.v("night") == "off"), true),
                Section("Hide controls when idle", options(s, "idle", listOf("off", "1", "5")), true, if (s.v("idle") != "off") "The clock and picture stay. Any button brings the controls back." else ""))
            "screensaver" -> listOf(
                Section("Start after", options(s, "saver", listOf("off", "5", "10", "15")), true),
                Section("Photos", options(s, "svsrc", listOf("like", "every", "builtin")), true),
                Section("Each slide", options(s, "svtime", listOf("15", "30", "60")), true),
                Section("", listOf(Item("Arrangement and clock", more = true, act = { it.push(DetailScreen("saverlook")) }), Item("Start the screensaver now", act = { it.push(SaverScreen()) }))))
            "saverlook" -> listOf(
                Section("Arrangement", options(s, "svlay", listOf("mix", "single", "mosaic")), true),
                Section("Photo motion", options(s, "svmotion", listOf("drift", "still")), true),
                Section("Clock on the screensaver", listOf(choice(s, "svclock", "on", label = "Show")) + options(s, "svpos", listOf("move", "fixed"), !s.on("svclock")), true),
                Section("Also show", options(s, "svdate", listOf("on")) + options(s, "svmusic", listOf("on")) + options(s, "svphoto", listOf("on"))))
            "focus" -> {
                val inactive = !s.materialApplies()
                listOf(
                    Section("Focus style", options(s, "focus", listOf("type", "glass")), true),
                    Section("Material", options(s, "material", listOf("soft", "frost", "tint"), inactive), true,
                        if (inactive) if (flat) "Materials are available with a Photo background." else "Choose Glass focus or the Dock layout to use materials." else ""),
                    Section("Accent", options(s, "tint", listOf("none", "warm", "cool", "rose", "green"), flat), true),
                    Section("App row glass", options(s, "dglass", listOf("clear", "default", "solid"), flat || s.v("layout") != "dock"), true),
                    Section("", listOf(choice(s, "glow", "on", s.v("layout") !in listOf("dock", "console"), desc = "The focused app’s colour behind Home, in Dock and Console"),
                        choice(s, "sounds", "on", false, desc = "Soft clicks as you move, from the TV’s own sounds"))))
            }
            "performance" -> listOf(Section("Performance", options(s, "perf", listOf("auto", "full", "balanced", "potato")), true, when (s.tier) {
                "potato" -> "No animations, drift, weather effects or moving wallpapers. Your look and apps stay the same."
                "balanced" -> "Focus still slides, but nothing animates while Home just sits there: no drift, weather effects or moving wallpapers."
                else -> "Every animation and effect you switch on." }),
                Section("", listOf(Item("Add-ons", act = { it.push(DetailScreen("addons")) }),
                    Item("Close background apps", "Frees memory that apps you left still hold", act = { sh ->
                        sh.note = T("Closing background apps…")
                        Thread { val mb = sh.bridge.closeBackgroundApps(); sh.post { sh.note = null; if (mb < 0) sh.error = "Couldn’t close background apps." else sh.note = T("Background apps closed · $mb MB freed") } }.start()
                    }))))
            "addons" -> listOf(Section("", listOf(choice(s, "aha", "on", desc = T("Lights, switches and cameras") + " · " + T("Some cost on a slow TV")), choice(s, "aad", "on", desc = T("Ads blocked today, and a pause button") + " · " + T("Light on a slow TV"))), reason = "An add-on isn’t loaded until you switch it on. Each one says what it costs on a slow TV.")) +
                listOfNotNull(
                    if (s.on("aha")) Section("Settings", listOf(Item("Home Assistant", haLine(s), act = { it.push(DetailScreen("ha")) }))) else null,
                    if (s.on("aad")) Section(if (s.on("aha")) "" else "Settings", listOf(Item("Pi-hole and AdGuard", adLine(s), act = { it.push(DetailScreen("adblock")) }))) else null)
            "ha" -> { val m = Ha.model(); val phoneOn = SettingsScreen.phoneOn(s)
                listOfNotNull(
                    Section("", listOf(Item("Connection", Ha.status(s), act = { it.bridge.haRefresh(); it.poke++ })), reason = if (m.configured) m.url.removePrefix("https://").removePrefix("http://") else ""),
                    if (!m.configured) Section("", if (s.phone != null && !phoneOn) listOf(Item("Phone companion", "Turn it on to connect Home Assistant", more = true, act = { it.push(DetailScreen("phone")) })) else emptyList(),
                        reason = if (phoneOn) "In Shore Companion, open Home Assistant and enter your server’s address and a long-lived access token." else "Home Assistant is set up from the phone companion, so the token never needs typing on the TV.") else null,
                    if (m.configured && m.areas.isNotEmpty()) Section("Rooms", m.areas.map { name -> Item(name, tick = true, applied = m.selected.isEmpty() || name in m.selected, act = { Ha.toggleArea(it, name) }) },
                        reason = "Rooms are Home Assistant’s areas. Devices hidden there stay hidden here.") else null,
                    if (m.configured) { val bell = Info.ha.optString("doorbell"); val cam = Info.ha.optString("doorcam")
                        Section("Doorbell", listOf(Item("Doorbell", if (bell.isEmpty()) "Off" else Ha.label(Ha.doorbells(), bell), more = true, act = { it.push(DetailScreen("hadoor")) }),
                            Item("Camera to show", if (cam.isEmpty()) "None" else Ha.label(Ha.cameras(), cam), more = true, disabled = bell.isEmpty(), act = { it.push(DetailScreen("hadoorcam")) })),
                            reason = if (bell.isNotEmpty()) "When it rings, Shore shows the camera. Over another app, a short note appears instead." else "Pick what rings, and Shore shows your door camera when someone’s there.") } else null,
                    if (m.configured) Section("", listOf(Item("Disconnect Home Assistant", act = { it.bridge.haForget(); it.poke++ }))) else null)
            }
            "hadoor", "hadoorcam" -> { val door = group == "hadoor"; val bell = Info.ha.optString("doorbell"); val cam = Info.ha.optString("doorcam")
                val list = if (door) Ha.doorbells() else Ha.cameras(); val cur = if (door) bell else cam
                fun pick(sh: Shore, id: String) { if (door) sh.bridge.haDoorbell(id, if (id.isEmpty()) "" else cam) else sh.bridge.haDoorbell(bell, id) }
                listOf(Section("", listOf(Item(if (door) "Off" else "None", tick = true, radio = true, applied = cur.isEmpty(), act = { pick(it, "") })) +
                    list.take(40).map { (id, name) -> Item(name, id, tick = true, radio = true, applied = cur == id, act = { pick(it, id) }) },
                    reason = if (!door) "" else if (list.isNotEmpty()) "Doorbells from Ring, Nest, Reolink and others appear as events in Home Assistant." else "Nothing that rings was found in the rooms you show."))
            }
            "adblock" -> {
                // As adSections() in addons/adblock-ui.js: the connection, On or a pause, and Disconnect.
                val m = runCatching { JSONObject(AdBlock.get(s.ctx).info()) }.getOrDefault(JSONObject()); s.tick
                val configured = m.optBoolean("configured"); val ok = configured && m.optString("status") == "ok"
                val blocking = m.optBoolean("blocking", true); val until = m.optLong("until"); val now = System.currentTimeMillis()
                val status = when {
                    !configured || m.optString("status") == "setup" -> "Set up on your phone"
                    m.optString("status") == "error" -> when (m.optString("error")) { "auth" -> "The server refused the password"; "network" -> "Couldn’t reach the server"; else -> "The server didn’t answer as expected" }
                    !ok -> "Connecting…"
                    else -> Info.adLine(s)
                }
                val url = m.optString("url").replace(Regex("^https?://"), "")
                listOfNotNull(
                    Section("", listOf(Item("Connection", status, act = { it.bridge.adRefresh() })),
                        reason = if (configured && url.isNotEmpty()) (if (m.optString("kind") == "adguard") "AdGuard Home" else "Pi-hole") + " · " + url else ""),
                    if (!configured) Section("", emptyList(), reason = "Type the server’s address and password in the phone companion, on the Add-ons tab. They stay on the TV.") else null,
                    if (configured) Section("Blocking", listOf(Item("On", tick = true, radio = true, applied = blocking, disabled = !ok, act = { it.bridge.adPause(0) })) +
                        listOf(5, 30, 60).map { n -> Item("Pause $n min", tick = true, radio = true, disabled = !ok,
                            applied = !blocking && until > now && Math.abs(until - now - n * 60_000L) < 60_000L * maxOf(1, n / 2), act = { it.bridge.adPause(n) }) },
                        reason = if (blocking) "Pausing lets a blocked site or app work for a while; blocking comes back on its own." else "") else null,
                    if (configured) Section("", listOf(Item("Disconnect", "Forget the server and its password", act = { it.bridge.adForget() }))) else null)
            }
            "phone" -> {
                val p = runCatching { JSONObject(s.bridge.phoneInfo()) }.getOrDefault(JSONObject())
                val on = p.optBoolean("enabled"); val n = p.optInt("count")
                val mine = "phone" in s.source.split(",")
                listOf(Section("", listOf(Item("Phone companion", "Send photos and change settings from your phone", tick = true, applied = on, act = { it.bridge.phoneEnable(!on); it.poke++ })),
                        reason = if (on) "" else "The companion runs on your home Wi-Fi only and needs this code to pair."),
                    Section("Wallpaper", listOfNotNull(
                        Item("My photos", tick = true, applied = mine, disabled = flat || n == 0, act = { sh ->
                            val list = sh.source.split(",").filter { it.isNotEmpty() }.toMutableList()
                            if (mine) { if (list.size > 1) list.remove("phone") } else list.add("phone")
                            sh.source = list.joinToString(","); sh.save(); if (!mine) sh.bridge.onlineSource("phone", false) }),
                        if (n > 0) Item("Remove all my photos", count(n, "photo", "photos"), act = { it.bridge.phoneClear(); it.poke++ }) else null,
                        if (on) Item("Forget paired phones", act = { it.bridge.phoneForget(); it.note = "Paired phones forgotten. Scan the new code."; it.poke++ }) else null),
                        reason = if (flat) "Choose Photo in Background to use online wallpapers." else if (n == 0) "Send a photo from your phone first." else ""))
            }
            "rotation" -> listOf(Section("", MODES.map { (id, name) -> Item(name, tick = true, radio = true, applied = s.mode == id, disabled = flat, act = { it.set("mode", id) }) },
                reason = if (flat) "Choose Photo in Background to use rotation." else "")) +
                if (s.mode == "tod" && !flat) listOf(Section("Parts of the day", PARTS.map { (id, name, _) ->
                    Item(name, s.wallFor[id]?.let { w -> s.wallOf(w).name } ?: "Automatic", act = { it.push(DetailScreen("todpart", part = id)) }) },
                    reason = "Morning from 5, day from 11, evening from 17 and night from 21.")) else emptyList()
            "todpart" -> { val pinned = s.wallFor[part]?.let { s.wallOf(it) }
                listOf(Section("", listOf(
                    Item("Automatic", "A different photo from your rotation each day", tick = true, radio = true, applied = pinned == null, act = { it.wallFor = it.wallFor - part; it.save() }),
                    Item(pinned?.name ?: "Choose a photo", thumb = pinned, tick = true, radio = true, applied = pinned != null, more = pinned == null,
                        act = { it.push(GalleryScreen { sh, w -> sh.wallFor = sh.wallFor + (part to w.id); sh.save(); sh.pop() }) })),
                    reason = if (part == "evening" || part == "night") "Automatic prefers darker photos." else "Automatic prefers brighter photos.")) }
            "online", "unsplash", "animated" -> {
                val info = runCatching { JSONObject(s.bridge.onlineInfo()) }.getOrDefault(JSONObject())
                val mine = SOURCES.filter { it.page == group && (it.id != "phone" || s.phone != null) }
                val items = mine.map { o ->
                    val on = o.id in s.source.split(",")
                    Item(if (o.page == "unsplash") T(o.name).removePrefix("Unsplash · ") else o.name, tick = true, applied = on, disabled = flat || o.key.isNotEmpty() && !info.optBoolean(o.key), act = { sh ->
                        val list = sh.source.split(",").filter { it.isNotEmpty() }.toMutableList()
                        if (on) { if (list.size > 1) list.remove(o.id) } else list.add(o.id)
                        sh.source = list.joinToString(","); sh.save(); if (!on) sh.bridge.onlineSource(o.id, false)
                    })
                } + if (group == "online") listOf(
                    Item(pageCount(s, "unsplash", "Unsplash themes"), more = true, disabled = flat, act = { it.push(DetailScreen("unsplash")) }),
                    Item(pageCount(s, "animated", "Animated wallpapers"), more = true, disabled = flat, act = { it.push(DetailScreen("animated")) })) else emptyList()
                val missing = mine.filter { it.key.isNotEmpty() && !info.optBoolean(it.key) }.map { it.key }.distinct()
                val failed = info.optString("failed").split(",").filter { it.isNotEmpty() && it in s.source.split(",") }
                listOf(Section("", items, reason = when {
                    flat -> "Choose Photo in Background to use online wallpapers."
                    failed.isNotEmpty() -> T("Couldn’t reach") + " " + failed.joinToString(", ") { id -> T(SOURCES.firstOrNull { it.id == id }?.name ?: id) } + ". " + T("Shore tries again later.")
                    missing.isNotEmpty() -> T(missing.joinToString(" and ") { k -> mapOf("unsplash" to "Unsplash", "pexels" to "Pexels", "klipy" to "Klipy")[k] ?: k } + (if (missing.size > 1) " need API keys" else " needs an API key") + " when the app is built. See the README.")
                    else -> T("Rotating") + " " + s.rotationPool.size + " " + T("photos") + "."
                }))
            }
            "screentime" -> listOf(Section("", (s.home + s.lock.limits.keys.filter { it !in s.home }).mapNotNull { s.app(it) }.filter { !it.input && it.pkg.isNotEmpty() }.map { a ->
                val m = s.lock.limits[a.id] ?: 0
                val used = if (m > 0) runCatching { JSONObject(s.bridge.screenInfo()).optJSONObject(a.pkg)?.optInt("used") }.getOrNull() else null
                Item(s.nameOf(a), if (m == 0) "No limit" else T(limitName(m)) + (used?.let { " · " + T("$it min today") } ?: ""), app = a, act = { it.push(DetailScreen("screenapp", a.id)) })
            }, reason = "A daily limit counts while the app is on screen and starts again at midnight. When it runs out, Shore comes back; the PIN gives 30 more minutes."))
            "screenapp" -> listOf(Section("Each day", listOf(0, 30, 60, 90, 120, 180).map { m ->
                Item(limitName(m), tick = true, radio = true, applied = (s.lock.limits[app] ?: 0) == m, act = { sh ->
                    sh.lock = sh.lock.copy(limits = if (m == 0) sh.lock.limits - app else sh.lock.limits + (app to m)); sh.save(); sh.syncLimits()
                })
            }))
            "health" -> { s.poke; listOf(Section("", healthItems(s))) }
            "remote" -> { s.poke
                val r = remoteInfo(s); val keys = r.optJSONArray("keys") ?: JSONArray(); val service = r.optBoolean("service")
                listOf(Section("", (0 until keys.length()).map { n -> val k = keys.getJSONObject(n)
                    Item(buttonName("${k.optInt("code")}|${k.optString("name")}"), actionName(s, k.optString("action")), act = { it.push(DetailScreen("remotepick", part = "${k.optInt("code")}|${k.optString("name")}")) })
                } + listOfNotNull(
                    Item(if (s.remoteLearning) "Press a button on the remote…" else "Assign a button…", disabled = !service, act = { sh -> sh.remoteLearn() }),
                    if (!service) Item("Accessibility settings", act = { it.bridge.accessibilitySettings() }) else null),
                    reason = when {
                        r.optBoolean("blocked") -> "The TV stopped “Shore Home button” after a restart. Allow Shore to auto start in TV Guard, then switch the service off and on again."
                        !service -> "Turn on “Shore Home button” in Settings › System › Accessibility to assign buttons."
                        s.remoteLearning -> "Waiting for a button. Any other key cancels."
                        s.remoteMissed -> "No button arrived. The TV handles that button before Shore sees it, so it can’t be reassigned."
                        keys.length() > 0 -> "Assigned buttons work everywhere, even inside apps."
                        else -> "Assign the app buttons or the TV button to something else."
                    }))
            }
            "remotepick" -> { s.poke
                val code = part.substringBefore("|").toIntOrNull() ?: 0; val current = remoteAction(s, code)
                val pick: (String) -> (Shore) -> Unit = { v -> { sh -> sh.bridge.remoteSet(code, part.substringAfter("|"), v); sh.poke++; while (sh.top is DetailScreen && (sh.top as DetailScreen).group != "remote") sh.pop() } }
                fun choose(v: String, label: String) = Item(label, tick = true, radio = true, applied = current == v, act = pick(v))
                val ins = s.inputs.filter { it.state == 0 && it.id !in s.hidein }.take(3)
                listOfNotNull(Section("Action", listOf(choose("default", "Default"), choose("home", "Shore Home"), choose("none", "Do nothing"), choose("screensaver", "Screensaver"), choose("sleep", "Sleep timer"))),
                    if (ins.isNotEmpty()) Section("Inputs", ins.map { choose("input:${it.id}", s.nameOf(it)) }, true) else null,
                    Section("App", listOf(Item(if (current.startsWith("app:")) actionName(s, current) else "An app", more = true, act = { it.push(DetailScreen("remoteapp", part = part)) })),
                        reason = when (current) { "default" -> "Default keeps what the TV normally does."; "sleep" -> "Each press: 30, 60, 90, 120 minutes, then off."; else -> "" }))
            }
            "remoteapp" -> {
                val code = part.substringBefore("|").toIntOrNull() ?: 0; val current = remoteAction(s, code)
                val apps = s.home.mapNotNull { s.app(it) }.filter { !it.input && it.pkg.isNotEmpty() && s.installed(it.id) }
                listOf(Section("", apps.take(8).map { a -> Item(s.nameOf(a), tick = true, radio = true, applied = current == "app:${a.pkg}", app = a, act = { sh ->
                    sh.bridge.remoteSet(code, part.substringAfter("|"), "app:${a.pkg}"); sh.poke++; while (sh.top is DetailScreen && (sh.top as DetailScreen).group != "remote") sh.pop() }) }
                    .ifEmpty { listOf(Item("No apps on Home", disabled = true)) },
                    reason = if (apps.size > 8) "Showing your first 8 Home apps." else "These are the apps on your Home screen."))
            }
            "lock" -> lockSections(s)
            "lockapps" -> listOf(Section("", s.home.mapNotNull { s.app(it) }.filter { !it.input }.map { a ->
                Item(s.nameOf(a), tick = true, applied = a.id in s.lock.apps, app = a, act = { sh -> sh.lock = sh.lock.copy(apps = if (a.id in sh.lock.apps) sh.lock.apps - a.id else sh.lock.apps + a.id); sh.save() }) },
                reason = "Locked apps ask for the PIN before they open, from Home, All apps and Continue watching."))
            "updates" -> { s.poke
                val u = runCatching { JSONObject(s.bridge.updateInfo()) }.getOrDefault(JSONObject()); val st = u.optString("status")
                val ready = st == "available" || st == "ready"; val latest = u.optString("latest"); val current = u.optString("current")
                val main = when {
                    st == "downloading" -> Item(T("Downloading Shore") + " $latest", "${u.optInt("progress")}%")
                    st == "installing" -> Item("Opening the installer…", "Android asks you to confirm")
                    ready && u.optBoolean("personal") -> Item(T("Shore $latest is out"), "Rebuild Shore to update", act = { it.bridge.updateCheck(); it.poke++ })
                    ready -> Item(T("Install Shore") + " $latest", u.optString("title").ifEmpty { if (u.optLong("size") > 0) String.format("%.1f MB", u.optLong("size") / 1048576.0) else "" }, act = { it.bridge.updateInstall(); it.poke++ })
                    else -> Item(if (st == "checking") "Checking…" else "Check for updates", if (st == "current") T("Shore $current is the latest version") else T("You have Shore") + " $current", act = { it.bridge.updateCheck(); it.poke++ })
                }
                val notes = runCatching { JSONObject(s.bridge.updateNotes()) }.getOrNull()?.takeIf { (it.optJSONArray("items")?.length() ?: 0) > 0 }
                listOf(Section("", listOfNotNull(main,
                    Item("Check automatically", "Every few hours, when Shore opens", tick = true, applied = u.optBoolean("auto"), act = { it.bridge.updateAuto(!u.optBoolean("auto")); it.poke++ }),
                    notes?.let { n -> Item(T("What’s new in Shore") + " " + n.optString("version"), n.optString("title"), act = { sh -> val a = n.getJSONArray("items"); sh.push(WhatsNewScreen(n.optString("version"), n.optString("title"), (0 until a.length()).map { a.optString(it) })) }) }),
                    reason = when {
                        st == "error" -> u.optString("error")
                        u.optBoolean("personal") -> if (ready) "You built this copy of Shore yourself, so it doesn’t replace itself with the public APK. Pull the latest source, then build and install the new APK." else ""
                        ready && !u.optBoolean("canInstall") -> "First, Shore asks for permission to install apps. Allow it, then come back and press OK again."
                        else -> "Updates come from Shore’s public releases. Android asks you to confirm, and your settings and photos stay."
                    }))
            }
            else -> listOf(Section("", listOf(
                Item("Google TV Home", "Open the Google TV Home screen", act = { it.bridge.systemHome() }),
                Item("TV settings", "Picture, sound and network settings", act = { it.bridge.settings() }),
                Item("Parental lock", if (s.lock.pin.isEmpty()) "Off" else "On", act = { it.push(DetailScreen("lock")) }),
                Item("Watch time", WatchTime.todayLine(s), act = { it.guarded { it.push(WatchTimeScreen()) } }),
                Item("Setup and health", healthLine(s), act = { it.push(DetailScreen("health")) }),
                Item("Shore updates", updateLine(s), act = { it.push(DetailScreen("updates")) }),
                Item("Support Shore", "Ko-fi, with a code for your phone", more = true, act = { supportShore(it) }),
                remoteInfo(s).optJSONArray("keys")?.length().let { n -> Item("Remote buttons", if ((n ?: 0) == 0) "Reassign the app and TV buttons" else if (n == 1) "1 button assigned" else "$n buttons assigned", act = { it.remoteMissed = false; it.push(DetailScreen("remote")) }) })))
        }
    }

    /** lockSections() in main.js. */
    private fun lockSections(s: Shore): List<Section> {
        val l = s.lock; val pin = l.pin.isNotEmpty(); val n = l.apps.size
        val choose: (Shore) -> Unit = { sh -> sh.push(NewPinScreen { p -> sh.lock = sh.lock.copy(pin = Shore.pinHash(p)); sh.unlocked = true; sh.save(); sh.note = "PIN saved" }) }
        return listOf(
            Section("", if (pin) listOf(Item("Change PIN", act = choose), Item("Turn off the lock", "Forgets the PIN and unlocks everything", act = { sh -> sh.lock = Lock(); if (sh.kids) Kids.set(sh, false); sh.save() }))
                else listOf(Item("Choose a PIN", "Four digits", act = choose))),
            Section("Ask for the PIN", listOf(
                Item("Settings", "Also Apps on Home and Quick actions", tick = true, applied = l.settings, disabled = !pin, act = { sh -> sh.lock = sh.lock.copy(settings = !sh.lock.settings); sh.save() }),
                Item("Apps", if (n == 0) "None" else if (n == 1) "1 app locked" else "$n apps locked", disabled = !pin, act = { it.push(DetailScreen("lockapps")) }),
                Item("Kids mode", if (s.kids) "On" else "Off", disabled = !pin, act = { it.push(DetailScreen("kids")) }),
                l.limits.size.let { m -> Item("Screen time", if (m == 0) "No limits" else if (m == 1) "1 app limited" else "$m apps limited", disabled = !pin, act = { it.push(DetailScreen("screentime")) }) }),
                reason = if (pin) "Forgot the PIN? Clearing Shore’s storage in the TV’s Android settings removes it, along with Shore’s other settings." else "Choose a PIN first."))
    }

    private fun iconName(s: Shore, id: String) = when (val c = s.iconFor[id] ?: "auto") {
        "auto" -> "Automatic"; "own" -> "App’s own icon"; "mono" -> "One colour"
        else -> c.removePrefix("mark:").let { Catalog.BRAND_NAMES[it] ?: it.replaceFirstChar { ch -> ch.uppercase() } }
    }

    private fun pageCount(s: Shore, page: String, label: String): String { val n = SOURCES.count { it.page == page && it.id in s.source.split(",") }; return if (n > 0) T(label) + " · " + n else label }
    private fun limitName(m: Int) = when { m == 0 -> "No limit"; m < 60 -> "$m minutes"; m == 60 -> "1 hour"; m == 90 -> "1½ hours"; else -> "${m / 60} hours" }
    private fun remoteInfo(s: Shore) = runCatching { JSONObject(s.bridge.remoteInfo()) }.getOrDefault(JSONObject())
    private fun remoteAction(s: Shore, code: Int): String { val k = remoteInfo(s).optJSONArray("keys") ?: return "default"
        return (0 until k.length()).map { k.getJSONObject(it) }.firstOrNull { it.optInt("code") == code }?.optString("action") ?: "default" }
    private fun actionName(s: Shore, action: String): String = when {
        action == "home" -> "Shore Home"; action == "none" -> "Does nothing"; action == "screensaver" -> "Screensaver"; action == "sleep" -> "Sleep timer"
        action.startsWith("app:") -> (s.installed + s.apps).firstOrNull { !it.input && it.pkg == action.removePrefix("app:") }?.let(s::nameOf) ?: action.removePrefix("app:")
        action.startsWith("input:") -> s.inputs.firstOrNull { it.id == action.removePrefix("input:") }?.let(s::nameOf) ?: "TV input"
        else -> action
    }
    private fun updateLine(s: Shore): String {
        val u = runCatching { JSONObject(s.bridge.updateInfo()) }.getOrDefault(JSONObject())
        return when (u.optString("status")) { "checking" -> "Checking…"; "downloading" -> T("Downloading") + " ${u.optInt("progress")}%"; "installing" -> "Opening the installer…"
            "available", "ready" -> T("Update available:") + " " + u.optString("latest"); "error" -> "Couldn’t check for updates"; else -> T("Version") + " " + u.optString("current") }
    }
    /** Setup and health (healthItems in main.js): what Shore needs from the TV, each with OK to fix it. */
    private fun healthItems(s: Shore): List<Item> {
        val r = remoteInfo(s); val service = r.optBoolean("service"); val blocked = r.optBoolean("blocked")
        val access = Info.playing.optBoolean("access")
        val info = runCatching { JSONObject(s.bridge.onlineInfo()) }.getOrDefault(JSONObject())
        val failed = info.optString("failed").split(",").filter { it.isNotEmpty() && it in s.source.split(",") }
        val ph = runCatching { JSONObject(s.bridge.phoneInfo()) }.getOrDefault(JSONObject())
        val u = runCatching { JSONObject(s.bridge.updateInfo()) }.getOrDefault(JSONObject()); val ready = u.optString("status").let { it == "available" || it == "ready" }
        return listOfNotNull(
            Item("Home button opens Shore", if (!service) "Turn on Shore in Accessibility" else if (blocked) "Blocked after a restart: turn it off and on" else "Working", tick = true, radio = true, applied = service && !blocked, act = { it.bridge.accessibilitySettings() }),
            Item("Show what’s playing", if (access) "Working" else "Allow Shore in Notification access", tick = true, radio = true, applied = access, act = { it.bridge.nowPlayingSettings() }),
            if (s.online != null) Item("Wallpaper sources", if (failed.isNotEmpty()) T("Couldn’t reach") + " " + failed.joinToString(", ") { id -> T(SOURCES.firstOrNull { it.id == id }?.name ?: id) } else T("Rotating") + " " + s.rotationPool.size + " " + T("photos") + ".",
                tick = true, radio = true, applied = failed.isEmpty(), act = { it.push(DetailScreen("online")) }) else null,
            Item("Type from your phone", if (r.optBoolean("keyboard")) "On · use the Keyboard tab on your phone" else "Optional: turn on Shore phone keyboard in Accessibility", tick = true, radio = true, applied = r.optBoolean("keyboard"), act = { it.bridge.accessibilitySettings() }),
            if (s.phone != null) Item("Phone companion", if (ph.optBoolean("enabled")) (ph.optString("url").replace(Regex("^https?://"), "").let { if (it.isEmpty()) "On" else T("On") + " · " + it }) else "Send photos and change settings from your phone",
                tick = true, radio = true, applied = ph.optBoolean("enabled"), act = { it.push(DetailScreen("phone")) }) else null,
            Item("Shore updates", updateLine(s), tick = true, radio = true, applied = !ready && u.optString("status") != "error", act = { it.push(DetailScreen("updates")) }))
    }
    private fun healthLine(s: Shore): String {
        val n = healthItems(s).count { !it.applied && it.label != "Type from your phone" }
        return if (n == 0) "Everything is set up" else if (n == 1) "1 thing to check" else "$n things to check"
    }

    private fun haLine(s: Shore) = Ha.status(s)
    private fun adLine(s: Shore) = runCatching { JSONObject(s.bridge.adInfo()).let { if (it.optBoolean("connected")) "Connected" else "Set up on your phone" } }.getOrDefault("")

    private fun packs(s: Shore): List<Pair<String, String>> = runCatching {
        val a = JSONArray(s.bridge.iconPacks()); (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("id") to o.optString("name") } }
    }.getOrDefault(emptyList())

    companion object {
        val INPUT_NAMES = listOf("PlayStation", "Xbox", "Nintendo Switch", "Apple TV", "Fire TV", "Chromecast", "Steam Deck", "Game console", "Set-top box", "Blu-ray player", "Computer", "Soundbar", "Camera")
        class Source(val id: String, val name: String, val key: String = "", val page: String = "online")
        val SOURCES = listOf(Source("builtin", "Shore wallpapers"), Source("phone", "My photos"), Source("nasa", "NASA Astronomy Picture"), Source("nasalib", "NASA Image Library"),
            Source("bing", "Bing Picture of the Day"), Source("wikimedia", "Wikimedia Picture of the Day"), Source("picsum", "Random photos (Picsum)"),
            Source("unsplash-nature", "Unsplash · Nature and landscapes", "unsplash", "unsplash"), Source("unsplash-city", "Unsplash · Cities and architecture", "unsplash", "unsplash"),
            Source("unsplash-space", "Unsplash · Night sky and space", "unsplash", "unsplash"),
            Source("loops", "Bundled loops", "", "animated"), Source("pexels-ocean", "Pexels · Ocean waves", "pexels", "animated"), Source("pexels-rain", "Pexels · Rain on glass", "pexels", "animated"),
            Source("pexels-clouds", "Pexels · Clouds", "pexels", "animated"), Source("pexels-city", "Pexels · City at night", "pexels", "animated"),
            Source("klipy-lofi", "Klipy · Lofi", "klipy", "animated"), Source("klipy-rain", "Klipy · Cozy rain", "klipy", "animated"), Source("klipy-space", "Klipy · Space", "klipy", "animated"))
        /** Android key names for the TCL RC833 remote; unknown keys show their Android name. part is "code|name". */
        fun buttonName(part: String): String {
            val name = part.substringAfter("|", "")
            mapOf("KEYCODE_TV" to "TV button", "KEYCODE_PROG_RED" to "Red button", "KEYCODE_PROG_GREEN" to "Green button", "KEYCODE_PROG_YELLOW" to "Yellow button",
                "KEYCODE_PROG_BLUE" to "Blue button", "KEYCODE_GUIDE" to "Guide button", "KEYCODE_TV_INPUT" to "Input button", "KEYCODE_SETTINGS" to "Settings button",
                "KEYCODE_MENU" to "Menu button", "KEYCODE_BOOKMARK" to "Bookmark button")[name]?.let { return it }
            val n = if (name.startsWith("KEYCODE_")) name.removePrefix("KEYCODE_").lowercase().replace('_', ' ') + " button" else "Button " + part.substringBefore("|")
            return n.replaceFirstChar { it.uppercase() }
        }
    }
}

/** Choosing a PIN: four digits, then the same four again. */
class NewPinScreen(val done: (String) -> Unit) : Screen() {
    private var first = ""
    private val pad = PinScreen("") {}
    override fun key(s: Shore, k: String) {
        if (k == "back") { s.pop(); return }
        val before = pad.digits
        if (k.startsWith("char:")) { k.removePrefix("char:").takeIf { it.length == 1 && it[0].isDigit() }?.let { pad.digits += it } }
        else if (k == "ok" && pad.focusDigit() != null) pad.digits += pad.focusDigit()!!
        else if (k == "ok" && pad.focusDel()) pad.digits = pad.digits.dropLast(1)
        else pad.move(k)
        if (pad.digits.length == 4 && before.length == 3) {
            if (first.isEmpty()) { first = pad.digits; pad.digits = ""; pad.wrong = false }
            else if (first == pad.digits) { s.pop(); done(first) }
            else { first = ""; pad.digits = ""; pad.wrong = true }
        }
    }
    @Composable override fun Draw(s: Shore) = pad.Body(s, if (first.isEmpty()) "Choose a PIN" else "Enter it again", if (pad.wrong) "The PINs didn’t match. Choose one again." else "Four digits")
}
