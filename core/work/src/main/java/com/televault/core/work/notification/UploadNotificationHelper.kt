package com.televault.core.work.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.televault.core.work.service.UploadForegroundService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UploadNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        const val CHANNEL_ID = "televault_upload_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_PAUSE = "com.televault.ACTION_PAUSE"
        const val ACTION_RESUME = "com.televault.ACTION_RESUME"
        const val ACTION_CANCEL = "com.televault.ACTION_CANCEL"
    }

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TeleVault Upload Progress",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows real-time Telegram upload progress and multi-bot activity"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    @Volatile
    private var lastNotificationTimeMs = 0L
    @Volatile
    private var lastPercent = -1
    @Volatile
    private var lastFileName = ""
    @Volatile
    private var lastPaused: Boolean? = null

    fun buildUploadNotification(
        currentFileName: String,
        completedCount: Int,
        totalCount: Int,
        progressPercent: Int,
        isPaused: Boolean
    ): Notification {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val pauseIntent = Intent(context, UploadForegroundService::class.java).apply {
            action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
        }
        val pausePendingIntent = PendingIntent.getService(
            context,
            0,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(context, UploadForegroundService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPendingIntent = PendingIntent.getService(
            context,
            1,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentTitle = if (isPaused) {
            "Uploads Paused ($completedCount/$totalCount)"
        } else {
            "Uploading to Telegram ($completedCount/$totalCount)"
        }

        val contentText = if (isPaused) {
            "Paused: $currentFileName"
        } else {
            "Current: $currentFileName"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setProgress(100, progressPercent.coerceIn(0, 100), false)
            .setOngoing(!isPaused)
            .setOnlyAlertOnce(true)
            .apply {
                if (contentPendingIntent != null) {
                    setContentIntent(contentPendingIntent)
                }
            }
            .addAction(
                if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (isPaused) "Resume" else "Pause",
                pausePendingIntent
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Cancel",
                cancelPendingIntent
            )

        return builder.build()
    }

    @Synchronized
    fun updateProgress(
        currentFileName: String,
        completedCount: Int,
        totalCount: Int,
        progressPercent: Int,
        isPaused: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val percentChanged = progressPercent != lastPercent
        val fileChanged = currentFileName != lastFileName
        val pauseStateChanged = lastPaused != isPaused
        val isMilestone = progressPercent == 0 || progressPercent >= 100
        val timeElapsed = (now - lastNotificationTimeMs) >= 500L

        // Throttle rapid notification updates to prevent flooding system_server and freezing SystemUI gestures
        if (!fileChanged && !pauseStateChanged && !isMilestone && (!timeElapsed || !percentChanged)) {
            return
        }

        lastNotificationTimeMs = now
        lastPercent = progressPercent
        lastFileName = currentFileName
        lastPaused = isPaused

        val notification = buildUploadNotification(
            currentFileName = currentFileName,
            completedCount = completedCount,
            totalCount = totalCount,
            progressPercent = progressPercent,
            isPaused = isPaused
        )
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    fun cancelNotification() {
        notificationManager.cancel(NOTIFICATION_ID)
    }
}
