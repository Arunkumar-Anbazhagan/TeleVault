package com.televault.core.media.observer

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.televault.core.common.util.StructuredLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaContentObserver @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val scope = CoroutineScope(Dispatchers.IO)
    private var debounceJob: Job? = null
    private var isRegistered = false

    private var onNewMediaDetected: (() -> Unit)? = null

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            StructuredLogger.d("MediaContentObserver", "MediaStore content changed: $uri")

            // Debounce triggers so rapid burst shots / multiple downloads are batched
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(1200L)
                StructuredLogger.i("MediaContentObserver", "Debounce complete, triggering scan for new media (URI: $uri)")
                onNewMediaDetected?.invoke()

                // Secondary scan after 3.5s in case camera app was still writing or releasing file lock
                delay(3500L)
                onNewMediaDetected?.invoke()
            }
        }
    }

    fun startListening(callback: () -> Unit) {
        onNewMediaDetected = callback
        if (isRegistered) return

        try {
            context.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            context.contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            isRegistered = true
            StructuredLogger.i("MediaContentObserver", "ContentObserver registered for Images & Videos")
        } catch (e: Exception) {
            StructuredLogger.w("MediaContentObserver", "Failed to register ContentObserver: ${e.message}")
        }
    }

    fun triggerScanNow() {
        scope.launch {
            onNewMediaDetected?.invoke()
        }
    }

    fun stopListening() {
        if (!isRegistered) return
        try {
            context.contentResolver.unregisterContentObserver(observer)
            isRegistered = false
            debounceJob?.cancel()
            StructuredLogger.i("MediaContentObserver", "ContentObserver unregistered")
        } catch (e: Exception) {
            StructuredLogger.w("MediaContentObserver", "Failed to unregister ContentObserver: ${e.message}")
        }
    }
}
