package dev.fazepod.tools

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.SystemClock
import dev.fazepod.model.AirPodsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal interface AlertStore {
    var threshold: Int?
}

internal interface AlertSink {
    /** Without [alert] it only refreshes a notification that is still there, so a dismissed one stays away. */
    fun show(levels: Map<BatterySlot, Int>, alert: Boolean)
    fun clear()
}

/**
 * One notification for every low battery of the connected earbuds. See [LowBatteryMonitor] for when it appears.
 * It needs no work of its own, because it only reacts to [state]. Without the notification permission Android drops
 * the notification and nothing else happens.
 */
class BatteryAlerts internal constructor(
    private val store: AlertStore,
    private val sink: AlertSink,
    state: Flow<AirPodsState>,
    scope: CoroutineScope,
    clock: () -> Long,
) {
    /** [clock] must keep counting while the phone sleeps. */
    constructor(
        context: Context,
        state: Flow<AirPodsState>,
        scope: CoroutineScope,
        clock: () -> Long = SystemClock::elapsedRealtime,
    ) : this(PreferenceStore(context), NotificationSink(context), state, scope, clock)

    private val limit = MutableStateFlow(store.threshold)

    /** Percentage at or below which a battery is low. Null turns the alerts off. */
    val threshold: StateFlow<Int?> = limit.asStateFlow()

    init {
        scope.launch {
            val monitor = LowBatteryMonitor(clock)
            var last: Map<BatterySlot, Int>? = null
            combine(state, limit) { now, value -> monitor.update(now, value) }.collect {
                when {
                    it.alert -> sink.show(it.levels, alert = true)
                    it.levels == last -> Unit
                    // Also removes one left behind by a process that died.
                    it.levels.isEmpty() -> sink.clear()
                    else -> sink.show(it.levels, alert = false)
                }
                last = it.levels
            }
        }
    }

    /** Accepts null and the values in [OPTIONS]. */
    fun setThreshold(value: Int?) {
        require(value == null || value in OPTIONS)
        store.threshold = value
        limit.value = value
    }

    companion object {
        val OPTIONS = listOf(15, 20)
        internal const val DEFAULT = 15
    }
}

private class PreferenceStore(context: Context) : AlertStore {
    private val prefs = context.getSharedPreferences("battery_alerts", Context.MODE_PRIVATE)

    // Zero means that the user turned the alerts off.
    override var threshold: Int?
        get() = prefs.getInt("threshold", BatteryAlerts.DEFAULT).takeIf { it in BatteryAlerts.OPTIONS }
        set(value) = prefs.edit().putInt("threshold", value ?: 0).apply()
}

private class NotificationSink(private val context: Context) : AlertSink {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override fun show(levels: Map<BatterySlot, Int>, alert: Boolean) {
        if (!alert && manager.activeNotifications.none { it.id == NOTIFICATION }) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL, context.getString(R.string.tools_alert_channel), NotificationManager.IMPORTANCE_DEFAULT,
            )
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
        manager.notify(
            NOTIFICATION,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_battery_low)
                .setContentTitle(context.getString(R.string.tools_alert_title))
                .setContentText(levels.map { (slot, percent) -> text(slot, percent) }.joinToString("  ·  "))
                .setCategory(Notification.CATEGORY_STATUS)
                .setOnlyAlertOnce(!alert)
                .setAutoCancel(true)
                .setContentIntent(open?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) })
                .build(),
        )
    }

    override fun clear() = manager.cancel(NOTIFICATION)

    private fun text(slot: BatterySlot, percent: Int): String = when (slot) {
        BatterySlot.LEFT -> context.getString(R.string.tools_alert_left, percent)
        BatterySlot.RIGHT -> context.getString(R.string.tools_alert_right, percent)
        BatterySlot.CASE -> context.getString(R.string.tools_alert_case, percent)
        BatterySlot.SINGLE -> context.getString(R.string.tools_alert_single, percent)
    }

    private companion object {
        const val CHANNEL = "battery"

        /** The connection service uses 1. */
        const val NOTIFICATION = 2
    }
}
