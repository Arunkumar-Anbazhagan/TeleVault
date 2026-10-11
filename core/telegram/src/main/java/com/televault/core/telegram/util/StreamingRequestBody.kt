package com.televault.core.telegram.util

import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.InputStream

class StreamingRequestBody(
    private val contentTypeString: String,
    private val contentLengthBytes: Long,
    private val inputStreamProvider: () -> InputStream,
    private val onProgress: ((bytesUploaded: Long, totalBytes: Long) -> Unit)? = null
) : RequestBody() {

    override fun contentType(): MediaType? = contentTypeString.toMediaTypeOrNull()

    override fun contentLength(): Long = contentLengthBytes

    override fun writeTo(sink: BufferedSink) {
        val inputStream = inputStreamProvider()
        val buffer = ByteArray(64 * 1024)
        var uploaded = 0L

        try {
            var read: Int
            while (inputStream.read(buffer).also { read = it } != -1) {
                sink.write(buffer, 0, read)
                uploaded += read
                onProgress?.invoke(uploaded, contentLengthBytes)
            }
        } finally {
            inputStream.close()
        }
    }
}
