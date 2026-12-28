package dev.fazepod.widgets

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import dev.fazepod.bluetooth.PodsController
import dev.fazepod.bluetooth.PodsOwner
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.NoiseControlMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Asks for a mode. The button only changes when the earbuds confirm. Without a session, as in a process that has just
 * started, it asks for a recovery instead and the widget is redrawn as not connected.
 */
internal class NoiseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val name = parameters[MODE]
        val mode = NoiseControlMode.entries.find { it.name == name }
        withContext(Dispatchers.Main.immediate) {
            (context.applicationContext as? PodsOwner)?.pods?.let { ask(it, mode) }
        }
        PodsWidgets.update(context)
    }

    private fun ask(pods: PodsController, mode: NoiseControlMode?) {
        if (pods.state.value.phase != ConnectionPhase.CONNECTED) return pods.recover()
        if (mode != null) pods.noise(mode)
    }

    companion object {
        val MODE = ActionParameters.Key<String>("mode")
    }
}
