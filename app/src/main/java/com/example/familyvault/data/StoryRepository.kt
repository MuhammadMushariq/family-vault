package com.example.familyvault.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.familyvault.core.network.ApiService
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.AppError
import com.example.familyvault.core.network.RecordingDto
import com.example.familyvault.core.network.RecordingPage
import com.example.familyvault.core.network.UpdateRecordingRequest
import com.example.familyvault.core.network.apiCall
import com.example.familyvault.core.util.textPart
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Story categories from the PRD, with the words shown in the app. */
enum class StoryCategory(val label: String) {
    CHILDHOOD("Childhood"),
    FAMILY_HISTORY("Family History"),
    LIFE_EXPERIENCES("Life Experiences"),
    MARRIAGE("Marriage"),
    TRADITIONS("Traditions"),
    ADVICE("Advice"),
    HISTORICAL_EVENTS("Historical Events"),
    FUTURE_MESSAGES("Messages for the Future");

    companion object {
        fun from(api: String?) = entries.firstOrNull { it.name == api }
    }
}

/** What the Save Story form sends. Dates are partial dates ("2026", "2026-11-28") or null. */
data class StoryInput(
    val title: String,
    val description: String,
    val category: StoryCategory?,
    val speakerProfileId: String?,
    val recordedDate: String?,
    val location: String,
    val visibility: Visibility,
    val allowedUserIds: List<String>,
)

/** A recording picked from the phone, copied into the app's cache so it can be played and uploaded. */
data class ImportedAudio(val file: File, val durationSec: Int)

@Singleton
class StoryRepository @Inject constructor(
    private val api: ApiService,
    private val families: FamilyRepository,
    private val json: Json,
    private val http: OkHttpClient,
    @ApplicationContext private val context: Context,
) {
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits after a story is added, edited or deleted. */
    val changes: SharedFlow<Unit> = _changes

    suspend fun page(category: StoryCategory?, query: String?, cursor: String?, speakerId: String? = null, limit: Int = 20): Result<RecordingPage> =
        apiCall { api.recordings(families.requireFamilyId(), category?.name, speakerId, query?.trim()?.takeIf { it.isNotEmpty() }, cursor, limit) }

    suspend fun get(id: String): Result<RecordingDto> = apiCall { api.recording(id) }

    suspend fun upload(file: File, durationSec: Int, waveform: List<Int>, input: StoryInput, onProgress: (Float) -> Unit): Result<RecordingDto> = apiCall {
        if (file.length() > MAX_AUDIO_BYTES) throw AppError("This recording is too large to upload (over 200 MB).")
        val fields = buildMap {
            put("title", textPart(input.title.trim()))
            put("description", textPart(input.description.trim()))
            put("category", textPart(input.category?.name.orEmpty()))
            put("speakerProfileId", textPart(input.speakerProfileId.orEmpty()))
            put("recordedDate", textPart(input.recordedDate.orEmpty()))
            put("location", textPart(input.location.trim()))
            put("durationSec", textPart(durationSec.coerceAtLeast(1).toString()))
            put("waveform", textPart(waveform.joinToString(",")))
            put("visibility", textPart(input.visibility.api))
            if (input.visibility == Visibility.SELECTED) put("allowedUserIds", textPart(json.encodeToString(input.allowedUserIds)))
        }
        val mime = when (file.extension.lowercase()) { "mp3" -> "audio/mpeg"; "wav" -> "audio/wav"; "ogg" -> "audio/ogg"; "aac" -> "audio/aac"; else -> "audio/mp4" }
        val part = MultipartBody.Part.createFormData("audio", file.name, FileRequestBody(file, mime, onProgress))
        api.createRecording(families.requireFamilyId(), fields, part)
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun update(id: String, input: StoryInput): Result<RecordingDto> = apiCall {
        api.updateRecording(
            id,
            UpdateRecordingRequest(
                title = input.title.trim(),
                description = input.description.trim(),
                category = input.category?.name ?: "",
                speakerProfileId = input.speakerProfileId ?: "",
                recordedDate = input.recordedDate ?: "",
                location = input.location.trim(),
                visibility = input.visibility.api,
                allowedUserIds = if (input.visibility == Visibility.SELECTED) input.allowedUserIds else emptyList(),
            ),
        )
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun updateTranscript(id: String, transcript: String): Result<RecordingDto> =
        apiCall { api.updateRecording(id, UpdateRecordingRequest(transcript = transcript.trim())) }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun delete(id: String): Result<Unit> = apiCall {
        val res = api.deleteRecording(id)
        if (!res.isSuccessful) throw retrofit2.HttpException(res)
    }.onSuccess { _changes.tryEmit(Unit) }

    /**
     * Downloads the audio once (through the signed-in client, so permissions are checked) and keeps it
     * in the app's cache, so playback and seeking are smooth even on a slow connection.
     */
    suspend fun audioFile(r: RecordingDto, onProgress: (Float) -> Unit): Result<File> = apiCall {
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "stories").apply { mkdirs() }
            val target = File(dir, "${r.id}.audio")
            if (target.exists() && target.length() == r.sizeBytes && r.sizeBytes > 0) return@withContext target
            val tmp = File(dir, "${r.id}.part")
            http.newCall(Request.Builder().url(ApiUrls.recordingAudio(r.id)).build()).execute().use { res ->
                if (!res.isSuccessful) throw AppError("Couldn't load this story. Please try again.")
                val body = res.body ?: throw AppError("Couldn't load this story. Please try again.")
                val total = body.contentLength().takeIf { it > 0 } ?: r.sizeBytes
                body.byteStream().use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (!tmp.renameTo(target)) { tmp.copyTo(target, overwrite = true); tmp.delete() }
            target
        }
    }

    /** Saves a copy to the phone's Downloads/Family Vault folder. */
    suspend fun saveToDownloads(r: RecordingDto): Result<Unit> = apiCall {
        val file = audioFile(r) {}.getOrThrow()
        withContext(Dispatchers.IO) {
            val safe = r.title.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "Family story" }.take(60)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, "$safe.m4a")
                put(MediaStore.Downloads.MIME_TYPE, "audio/mp4")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Family Vault")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw AppError("Couldn't save to Downloads.")
            try {
                resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: throw AppError("Couldn't save to Downloads.")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        }
    }

    /** Copies an audio file chosen from the phone (e.g. an old voice note) into the cache and reads its length. */
    suspend fun importAudio(uri: Uri): Result<ImportedAudio> = apiCall {
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            var name = "recording.m4a"
            var size = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 && !c.isNull(it) }?.let { name = c.getString(it) }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                }
            }
            if (size > MAX_AUDIO_BYTES) throw AppError("This recording is too large (over 200 MB).")
            val ext = name.substringAfterLast('.', "m4a").lowercase().take(5).ifEmpty { "m4a" }
            val dir = File(context.cacheDir, "recordings").apply { mkdirs() }
            val file = File(dir, "import_${System.currentTimeMillis()}.$ext")
            resolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
                ?: throw AppError("Couldn't open that file.")
            val durationMs = runCatching {
                MediaMetadataRetriever().run {
                    try {
                        setDataSource(file.absolutePath)
                        extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    } finally { release() }
                }
            }.getOrNull()
            if (durationMs == null || durationMs <= 0) {
                file.delete()
                throw AppError("That doesn't look like an audio recording. Please choose a voice note or audio file.")
            }
            ImportedAudio(file, ((durationMs + 500) / 1000).toInt().coerceAtLeast(1))
        }
    }

    companion object {
        const val MAX_AUDIO_BYTES = 200L * 1024 * 1024
    }
}

/** Streams a local file into an upload, reporting progress. */
private class FileRequestBody(private val file: File, mime: String, private val onProgress: (Float) -> Unit) : RequestBody() {
    private val type = mime.toMediaTypeOrNull()
    override fun contentType() = type
    override fun contentLength() = file.length()
    override fun writeTo(sink: BufferedSink) {
        val total = file.length().coerceAtLeast(1)
        file.source().use { source ->
            var written = 0L
            while (true) {
                val read = source.read(sink.buffer, 8192)
                if (read == -1L) break
                written += read
                sink.flush()
                onProgress((written.toFloat() / total).coerceIn(0f, 1f))
            }
        }
    }
}
