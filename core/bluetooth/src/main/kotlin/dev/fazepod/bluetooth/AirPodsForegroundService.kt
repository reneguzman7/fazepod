package dev.fazepod.bluetooth

import android.app.*
import android.content.Intent
import android.os.IBinder
import android.util.Log
import dev.fazepod.model.ConnectionPhase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

/**
 * Runs while AAP is confirmed and stops itself when the session ends or a reconnection takes too long. Stopping it
 * from outside could race startForeground, which Android treats as a crash.
 */
@OptIn(ExperimentalCoroutinesApi::class) // mapLatest
class AirPodsForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    private var watcher: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            (application as PodsOwner).pods.disconnect()
            stopSelf()
            return START_NOT_STICKY
        }
        val channel = NotificationChannel(
            CHANNEL, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW
        )
        channel.setSound(null, null)
        channel.enableVibration(false)
        channel.enableLights(false)
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
        val session = (application as PodsOwner).pods.session
        try {
            startForeground(NOTIFICATION, notification(notificationBlocks(session.value)))
        } catch (error: RuntimeException) {
            Log.w(LogTags.SERVICE, "foreground=${error.javaClass.simpleName}")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        // After startForeground, because Android refuses to delete a channel that a foreground service still uses.
        manager.deleteNotificationChannel(OLD_CHANNEL)
        watcher?.cancel()
        watcher = scope.launch {
            val posting = launch {
                session.filter { it.phase == ConnectionPhase.CONNECTED }.map { notificationBlocks(it) }
                    .distinctUntilChanged()
                    .collect { manager.notify(NOTIFICATION, notification(it)) }
            }
            session.map { notificationGrace(it.phase) }.distinctUntilChanged()
                .mapLatest { grace -> if (grace == null) awaitCancellation() else delay(grace) }
                .first()
            posting.cancelAndJoin()
            // Ignored by Android if a newer session has already asked for the service.
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    /** Without the drawings, the plain text keeps the service in the foreground. */
    private fun notification(blocks: List<NotificationBlock>): Notification {
        val text = notificationText(blocks)
        return try {
            builder(text)
                .setStyle(Notification.DecoratedCustomViewStyle())
                .setCustomContentView(notificationViews(blocks, expanded = false))
                .setCustomBigContentView(notificationViews(blocks, expanded = true))
                .build()
        } catch (error: RuntimeException) {
            Log.w(LogTags.SERVICE, "views=${error.javaClass.simpleName}")
            builder(text).setStyle(Notification.BigTextStyle().bigText(text)).build()
        }
    }

    private fun builder(text: String): Notification.Builder {
        val open = packageManager.getLaunchIntentForPackage(packageName)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, AirPodsForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_pods)
            .setContentTitle(applicationInfo.loadLabel(packageManager))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .addAction(Notification.Action.Builder(null, getString(R.string.notification_stop), stop).build())
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "session_silent"
        /** Up to 0.6. Android ignores a badge change on an existing channel, so it needed a new one. */
        const val OLD_CHANNEL = "session"
        const val NOTIFICATION = 1
        const val ACTION_STOP = "dev.fazepod.action.STOP_SESSION"
    }
}
