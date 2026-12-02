package app.cleanframe.tv

import android.content.Intent
import android.media.tv.TvInputManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** The native Home: Compose on a 1920×1080 stage, fed by the same Java services the web interface used. */
class HomeActivity : ComponentActivity() {
    private lateinit var shore: Shore
    private lateinit var online: OnlineWallpapers
    private lateinit var phone: Companion
    private var tvInputs: TvInputManager? = null
    private val main = Handler(Looper.getMainLooper())
    private var okDown = 0L
    private var held = false
    private var resumed = false
    private val remoteListener = object : RemoteKeys.Listener {
        override fun learned(keyCode: Int, name: String, scanCode: Int) = runOnUiThread { shore.remoteLearned(keyCode, name) }
        override fun changed() = runOnUiThread { shore.poke++ }
    }
    private var whatsNewAt = System.currentTimeMillis() - 56_000 // first look 4 s after start, as in the web

    private val inputCallback = object : TvInputManager.TvInputCallback() {
        override fun onInputStateChanged(inputId: String, state: Int) = shore.refreshApps()
        override fun onInputAdded(inputId: String) = shore.refreshApps()
        override fun onInputRemoved(inputId: String) = shore.refreshApps()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        // Brand marks are SVG; animated wallpapers may be GIF.
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(this).components {
            add(coil.decode.SvgDecoder.Factory())
            add(if (android.os.Build.VERSION.SDK_INT >= 28) coil.decode.ImageDecoderDecoder.Factory() else coil.decode.GifDecoder.Factory())
        }.build())
        online = OnlineWallpapers(this)
        phone = Companion(this)
        online.setPhone(phone)
        val topShelf = TopShelf(this)
        shore = Shore(this, DeviceBridge(this, online, topShelf, phone), online, phone)
        Info.shelfIndex(topShelf.index())
        topShelf.setListener { j -> runOnUiThread { Info.shelfIndex(j) } }
        shore.load()
        shore.stack.add(HomeScreen())
        if (intent?.getBooleanExtra(Shell.EXTRA_SAVER, false) == true) shore.push(SaverScreen())
        wire()
        shore.refreshApps()
        if (!shore.migrated) migrate()
        tvInputs = getSystemService(TV_INPUT_SERVICE) as? TvInputManager
        tvInputs?.registerCallback(inputCallback, main)
        setContent { Stage { Root(shore) } }
    }

    private fun wire() {
        online.setListener { entries, _ -> runOnUiThread {
            if (entries != null) runCatching { shore.walls = Catalog.bundled(this) + Catalog.parse(JSONArray(entries), true) }
        } }
        phone.setCommands(object : Companion.Commands {
            override fun set(axis: String, value: String) = runOnUiThread { shore.companionSet(axis, value) }
            override fun restore(json: String) = runOnUiThread { shore.restore(json) }
            override fun theme(json: String) = runOnUiThread { Community.fromPhone(shore, json) }
            // The phone waits for the answer, so it can say when no app on the TV opens the link.
            override fun open(url: String): String {
                val done = java.util.concurrent.CountDownLatch(1); var result = "none"
                runOnUiThread { result = runCatching { Links.open(shore, url) }.getOrDefault("none"); done.countDown() }
                done.await(4, java.util.concurrent.TimeUnit.SECONDS)
                return result
            }
            override fun type(text: String, enter: Boolean) = runOnUiThread {
                val top = shore.top as? SearchScreen ?: SearchScreen().also { shore.push(it) }
                top.type(text, enter, shore)
            }
        })
        phone.setListener { online.phoneChanged() }
        HomeAssistant.get(this).setListener(object : HomeAssistant.Listener {
            override fun changed() { Thread { val j = runCatching { JSONObject(HomeAssistant.get(this@HomeActivity).info()) }.getOrNull(); if (j != null) runOnUiThread { Info.ha = j } }.start() }
            override fun camera(json: String) {}
            override fun doorbell(json: String) { runOnUiThread { Ha.rang(shore, json) } }
        })
        AdBlock.get(this).setListener { runOnUiThread { shore.tick++ } }
    }

    /** Preferences the web interface kept in localStorage move once into SharedPreferences, in the same JSON. */
    private fun migrate() {
        val web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                view.evaluateJavascript("localStorage.getItem('cleanframe.home.v1')||localStorage.getItem('cleanframe.shore.v1')||''") { raw ->
                    val text = runCatching { JSONArray("[$raw]").optString(0) }.getOrDefault("")
                    runCatching { JSONObject(text) }.getOrNull()?.let { shore.clean(it); shore.save() }
                    shore.markMigrated()
                    view.destroy()
                }
            }
        }
        web.loadDataWithBaseURL(Shell.ORIGIN + "/", "<html></html>", "text/html", "utf-8", null)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN; val up = e.action == KeyEvent.ACTION_UP
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
                if (down && e.repeatCount == 0) { okDown = e.eventTime; held = false }
                else if (down && !held && (e.isLongPress || e.eventTime - okDown > 600)) { held = true; shore.key("hold") }
                else if (up && !held) shore.key("ok")
                return true
            }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B -> { if (down && e.repeatCount == 0) shore.key("back"); return true }
            KeyEvent.KEYCODE_DEL -> { if (down) shore.key(if (shore.top is SearchScreen) "char:\b" else "back"); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { if (down) shore.key("left"); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { if (down) shore.key("right"); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { if (down) shore.key("up"); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) shore.key("down"); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> if (down && Info.playing(shore)) { shore.bridge.nowPlayingControl(Info.playing.optString("pkg"), "toggle"); return true }
        }
        val ch = e.unicodeChar
        if (down && ch > 32 && !Character.isISOControl(ch)) { shore.key("char:" + String(Character.toChars(ch)).lowercase()); return true }
        if (down && e.keyCode == KeyEvent.KEYCODE_SPACE) { shore.key("char: "); return true }
        return super.dispatchKeyEvent(e)
    }

    /** Android's own account picker: Shore never reads accounts itself, and keeps only the name before @. */
    fun chooseAccount() {
        val pick = android.accounts.AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)
        try { @Suppress("DEPRECATION") startActivityForResult(pick, 41) } catch (e: Exception) { shore.error = "This TV can’t show its accounts." }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == RESULT_OK) data?.getStringExtra(android.accounts.AccountManager.KEY_ACCOUNT_NAME)?.let { shore.pickProfile(it) }
    }

    private var lastHome = 0L

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(Shell.EXTRA_SAVER, false)) { if (shore.top !is SaverScreen) shore.push(SaverScreen()) }
        else if (intent.hasCategory(Intent.CATEGORY_HOME) || intent.getBooleanExtra(Shell.EXTRA_HOME_KEY, false)) {
            // Home twice in a row: the recent apps switcher.
            val now = android.os.SystemClock.uptimeMillis(); val twice = now - lastHome < 800; lastHome = if (twice) 0L else now
            shore.goHome(); (shore.stack.firstOrNull() as? HomeScreen)?.reset(shore)
            if (twice) shore.push(SwitcherScreen())
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true; Shell.front = true
        shore.refreshApps(); shore.everyMinute(true)
        if (shore.mode == "open" && shore.photo && shore.stack.size == 1) shore.rotate() // Each time Home opens
        online.refreshIfStale(); phone.resume()
        HomeAssistant.get(this).setActive(true); AdBlock.get(this).setActive(true)
        Updater.get(this).checkIfStale()
        RemoteKeys.listener = remoteListener // Classic Shore may have taken it
        shore.checkTimesUp(); shore.syncLimits(); shore.poke++
    }

    override fun onPause() {
        resumed = false; Shell.front = false
        RemoteKeys.learn(false); Beat.stop()
        HomeAssistant.get(this).setActive(false); AdBlock.get(this).setActive(false)
        super.onPause()
    }

    override fun onDestroy() {
        if (RemoteKeys.listener === remoteListener) { RemoteKeys.listener = null; RemoteKeys.learn(false) }
        tvInputs?.unregisterCallback(inputCallback)
        shore.bridge.topShelf?.setListener(null); online.setListener(null); HomeAssistant.get(this).setListener(null); AdBlock.get(this).setListener(null)
        phone.setListener(null); phone.setCommands(null); phone.stop()
        super.onDestroy()
    }

    @Composable
    private fun Root(s: Shore) {
        LaunchedEffect(Unit) {
            while (true) {
                Info.poll(s)
                val now = System.currentTimeMillis()
                val sec = s.on("csec")
                val changed = now / 60000 != s.minute / 60000
                if (sec || changed) s.minute = now
                if (changed) s.everyMinute(s.stack.size == 1)
                idleSaver(s, now)
                val idle = s.v("idle").toIntOrNull()
                if (idle != null && resumed && s.stack.size == 1 && !s.idleHidden && now - s.lastKey > idle * 60_000L) s.idleHidden = true
                if (resumed && now - whatsNewAt > 60_000) { whatsNewAt = now; s.checkWhatsNew(); s.checkUpdate(); s.checkNudge() }
                delay(if (sec) 1000 else 3000)
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val start = s.stack.indexOfLast { it.sheet }.coerceAtLeast(0)
            for (n in start until s.stack.size) s.stack[n].Draw(s)
        }
    }

    /** The screensaver starts after the chosen minutes without a key, only while Shore is in front. */
    private fun idleSaver(s: Shore, now: Long) {
        val min = s.v("saver").toIntOrNull() ?: return
        if (resumed && s.top !is SaverScreen && now - s.lastKey > min * 60_000L) s.push(SaverScreen())
    }
}
