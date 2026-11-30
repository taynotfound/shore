package app.cleanframe.tv

import android.service.dreams.DreamService
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.delay

/**
 * Shore as the TV's system screensaver: the same native screensaver as Home's, drawn on its own.
 * Only used where the TV lets the owner pick a third-party screensaver; any button wakes the TV as usual.
 */
class ShoreDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    private var online: OnlineWallpapers? = null

    override fun onCreate() {
        super.onCreate()
        saved.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = true
        val o = OnlineWallpapers(this); online = o
        val shore = Shore(this, DeviceBridge(this, o, null, null), o, null)
        shore.load()
        val saver = SaverScreen()
        shore.stack.add(saver)
        val view = ComposeView(this)
        window?.decorView?.let { it.setViewTreeLifecycleOwner(this); it.setViewTreeSavedStateRegistryOwner(this) }
        view.setViewTreeLifecycleOwner(this); view.setViewTreeSavedStateRegistryOwner(this)
        view.setContent {
            LaunchedEffect(Unit) { while (true) { Info.poll(shore); shore.minute = System.currentTimeMillis(); delay(if (shore.on("csec")) 1000 else 5000) } }
            Stage { saver.Draw(shore) }
        }
        setContentView(view)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onDetachedFromWindow() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        online?.setListener(null)
        super.onDetachedFromWindow()
    }
}
