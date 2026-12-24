package com.example.familyvault.core.util

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.example.familyvault.core.network.AppError
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source

const val MAX_PHOTO_BYTES = 20L * 1024 * 1024

fun textPart(value: String): RequestBody = value.toRequestBody("text/plain".toMediaTypeOrNull())

/**
 * Streams a picked photo straight from the device into the upload, reporting progress.
 * The original file is sent unchanged — preserving the original quality is a product principle.
 */
class UriRequestBody(
    private val resolver: ContentResolver,
    private val uri: Uri,
    private val mediaType: MediaType?,
    private val length: Long,
    private val onProgress: (Float) -> Unit,
) : RequestBody() {
    override fun contentType() = mediaType
    override fun contentLength() = length

    override fun writeTo(sink: BufferedSink) {
        val input = resolver.openInputStream(uri) ?: throw java.io.IOException("Can't open the photo")
        input.source().use { source ->
            var written = 0L
            while (true) {
                val read = source.read(sink.buffer, 8192)
                if (read == -1L) break
                written += read
                sink.flush()
                if (length > 0) onProgress((written.toFloat() / length).coerceIn(0f, 1f))
            }
        }
    }
}

fun photoPart(
    resolver: ContentResolver,
    uri: Uri,
    fieldName: String,
    onProgress: (Float) -> Unit = {},
): MultipartBody.Part {
    var size = -1L
    var name = "photo.jpg"
    resolver.query(uri, arrayOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val s = c.getColumnIndex(OpenableColumns.SIZE)
            val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
            if (n >= 0 && !c.isNull(n)) name = c.getString(n)
        }
    }
    if (size > MAX_PHOTO_BYTES) throw AppError("That photo is too large. Please choose one under 20 MB.", "TOO_LARGE")
    val type = (resolver.getType(uri) ?: "image/jpeg").toMediaTypeOrNull()
    return MultipartBody.Part.createFormData(fieldName, name, UriRequestBody(resolver, uri, type, size, onProgress))
}
