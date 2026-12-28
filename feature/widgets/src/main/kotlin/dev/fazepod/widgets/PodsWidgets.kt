package dev.fazepod.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import dev.fazepod.bluetooth.PodsOwner
import dev.fazepod.model.AirPodsState
import dev.fazepod.model.TransportCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What a widget draws. The language is part of it, because the texts are resolved while drawing. */
internal data class Frame(val snapshot: WidgetSnapshot, val language: String)

object PodsWidgets {
    private const val FILE = "widgets"
    private const val KEY = "snapshot"

    private val lock = Mutex()
    private val latest = MutableStateFlow<Frame?>(null)
    /** Composed widgets follow this, since Glance does not call provideGlance again while a session is alive. */
    internal val frames: StateFlow<Frame?> = latest.asStateFlow()
    /** What the placed widgets were last asked to draw. */
    private var pushed: Frame? = null

    /**
     * Call it whenever the session or the active device changes, and once when the process starts.
     * Only a visible change reaches the launcher, and only if a widget is placed.
     */
    suspend fun update(context: Context) {
        val app = context.applicationContext
        val changed = lock.withLock {
            // Null after an update that changed the format. The launcher may still show what the old version drew.
            val before = pushed?.snapshot ?: load(app)
            val next = refresh(app)
            val language = pushed?.language ?: next.language
            pushed = next
            val visible = before != next.snapshot
            if (visible) save(app, next.snapshot)
            visible || language != next.language
        }
        if (changed) push(app)
    }

    /** Current values for a widget about to be drawn, possibly in a process that has just started. */
    internal suspend fun prepare(context: Context): Frame = lock.withLock { refresh(context.applicationContext) }

    private suspend fun refresh(app: Context): Frame {
        val previous = latest.value?.snapshot ?: load(app) ?: WidgetSnapshot()
        val snapshot = withContext(Dispatchers.Main.immediate) { read(app, previous) }
        val frame = Frame(snapshot, app.resources.configuration.locales.toLanguageTags())
        latest.value = frame
        return frame
    }

    private fun read(app: Context, previous: WidgetSnapshot): WidgetSnapshot {
        // A restricted process, such as a backup, runs without our Application.
        val pods = (app as? PodsOwner)?.pods ?: return widgetSnapshot(
            AirPodsState(), previous.model, TransportCapabilities.Unknown,
            previous.device, previous.name, previous.simulated, previous,
        )
        val simulated = pods.fake.value
        val address = pods.address.value.takeIf { !simulated }
        val profile = pods.activeProfile.value?.takeIf { it.address == address }
        return widgetSnapshot(
            pods.state.value, profile?.model, pods.capabilities.value,
            address?.hashCode(), profile?.name, simulated, previous,
        )
    }

    private suspend fun push(app: Context) {
        val manager = AppWidgetManager.getInstance(app) ?: return
        val glance = GlanceAppWidgetManager(app)
        push(app, manager, glance, BatteryWidget(), BatteryWidgetReceiver::class.java)
        push(app, manager, glance, ControlWidget(), ControlWidgetReceiver::class.java)
    }

    private suspend fun push(
        app: Context,
        manager: AppWidgetManager,
        glance: GlanceAppWidgetManager,
        widget: PodsWidget,
        receiver: Class<*>,
    ) {
        for (id in manager.getAppWidgetIds(ComponentName(app, receiver))) {
            // Throws for a widget that was removed from the home screen meanwhile.
            val glanceId = try {
                glance.getGlanceIdBy(id)
            } catch (_: IllegalArgumentException) {
                null
            }
            if (glanceId != null) widget.update(app, glanceId)
        }
    }

    private suspend fun load(app: Context): WidgetSnapshot? = withContext(Dispatchers.IO) {
        decodeSnapshot(app.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))
    }

    private fun save(app: Context, snapshot: WidgetSnapshot) =
        app.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, snapshot.encode()).apply()
}
