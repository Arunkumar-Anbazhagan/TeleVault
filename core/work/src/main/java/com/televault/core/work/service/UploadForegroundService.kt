package com.televault.core.work.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.televault.core.common.util.StructuredLogger
import com.televault.core.telegram.tdlib.TdLibClientManager
import com.televault.core.work.engine.MultiBotUploadEngine
import com.televault.core.work.notification.UploadNotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class UploadForegroundService : Service() {

    @Inject
    lateinit var uploadEngine: MultiBotUploadEngine

    @Inject
    lateinit var notificationHelper: UploadNotificationHelper

    @Inject
    lateinit var tdLibClientManager: TdLibClientManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        StructuredLogger.i("UploadForegroundService", "Service created")

        val initialNotification = notificationHelper.buildUploadNotification(
            currentFileName = "Preparing uploads...",
            completedCount = 0,
            totalCount = 0,
            progressPercent = 0,
            isPaused = false
        )

        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }

        ServiceCompat.startForeground(
            this,
            UploadNotificationHelper.NOTIFICATION_ID,
            initialNotification,
            foregroundType
        )

        uploadEngine.setNotificationCallback { fileName, completed, total, percent, paused ->
            notificationHelper.updateProgress(
                currentFileName = fileName,
                completedCount = completed,
                totalCount = total,
                progressPercent = percent,
                isPaused = paused
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            UploadNotificationHelper.ACTION_PAUSE -> {
                StructuredLogger.i("UploadForegroundService", "Action PAUSE received")
                uploadEngine.pause()
            }
            UploadNotificationHelper.ACTION_RESUME -> {
                StructuredLogger.i("UploadForegroundService", "Action RESUME received")
                uploadEngine.resume()
            }
            UploadNotificationHelper.ACTION_CANCEL -> {
                StructuredLogger.i("UploadForegroundService", "Action CANCEL received")
                uploadEngine.stop()
                stopSelf()
            }
            else -> {
                serviceScope.launch {
                    try {
                        tdLibClientManager.autoConnectIfConfigured()
                    } catch (e: Exception) {
                        StructuredLogger.w("UploadForegroundService", "TDLib auto-connect warning: ${e.message}")
                    }
                    uploadEngine.start()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        uploadEngine.stop()
        notificationHelper.cancelNotification()
        StructuredLogger.i("UploadForegroundService", "Service destroyed")
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
