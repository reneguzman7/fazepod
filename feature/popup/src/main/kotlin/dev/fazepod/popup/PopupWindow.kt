package dev.fazepod.popup

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.*
import dev.fazepod.design.FazePodTheme
import dev.fazepod.model.Appearance

interface PopupSurface {
    var data: PopupData?
    fun show(item: PopupData, animate: Boolean)
    fun remove()
}

/** Own only the small bottom window. The app underneath retains input focus. */
class PopupWindow(
    context: Context,
    private val appearance: Appearance,
    private val dismiss: () -> Unit,
) : PopupSurface, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
    private val saved = SavedStateRegistryController.create(this)
    override val savedStateRegistry get() = saved.savedStateRegistry
    private val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    private val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    private val windowContext = context.createDisplayContext(display).createWindowContext(type, null)
    private val manager = windowContext.getSystemService(WindowManager::class.java)
    private val view = ComposeView(windowContext)
    override var data by mutableStateOf<PopupData?>(null)

    override fun show(item: PopupData, animate: Boolean) {
        saved.performAttach()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        data = item
        view.setContent { FazePodTheme(appearance) { BatteryPopup(data, animate, dismiss) } }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            // The system keeps the window above the navigation bar and the keyboard, so the content adds no insets.
            fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
                WindowInsets.Type.ime()
        }
        manager.addView(view, params)
        registry.currentState = Lifecycle.State.RESUMED
    }

    override fun remove() {
        if (view.parent != null) manager.removeViewImmediate(view)
        view.disposeComposition()
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
