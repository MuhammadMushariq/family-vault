package com.example.familyvault.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.AppError
import com.example.familyvault.core.network.UpdateMemoryRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.example.familyvault.core.network.ApiService
import com.example.familyvault.core.network.MemoryDto
import com.example.familyvault.core.network.MemoryPage
import com.example.familyvault.core.network.apiCall
import com.example.familyvault.core.util.photoPart
import com.example.familyvault.core.util.textPart
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

enum class Visibility(val api: String, val label: String, val explanation: String) {
    FAMILY("FAMILY", "Entire family", "Everyone in the family can see it"),
    SELECTED("SELECTED", "Selected people", "Only the people you choose"),
    ONLY_ME("ONLY_ME", "Only me", "Private — only you can see it");

    companion object {
        fun fromApi(v: String) = entries.firstOrNull { it.api == v } ?: FAMILY
    }
}

data class NewMemory(
    val photo: Uri,
    val title: String,
    val takenDate: String?,
    val description: String,
    val taggedProfileIds: List<String>,
    val visibility: Visibility,
    val allowedUserIds: List<String>,
)

/** Fields that can be changed after upload (the photo itself stays as it was). */
data class MemoryEdit(
    val title: String,
    val takenDate: String?,
    val description: String,
    val taggedProfileIds: List<String>,
    val visibility: Visibility,
    val allowedUserIds: List<String>,
)

@Singleton
class MemoryRepository @Inject constructor(
    private val api: ApiService,
    private val families: FamilyRepository,
    private val json: Json,
    private val http: OkHttpClient,
    @ApplicationContext private val context: Context,
) {
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits after a memory is added, so the Home grid and profiles can reload. */
    val changes: SharedFlow<Unit> = _changes

    suspend fun page(cursor: String?, limit: Int = 20): Result<MemoryPage> =
        apiCall { api.memories(families.requireFamilyId(), cursor, limit) }

    suspend fun get(id: String): Result<MemoryDto> = apiCall { api.memory(id) }

    /** Only works for memories you added (the server checks this too). */
    suspend fun update(id: String, m: MemoryEdit): Result<MemoryDto> = apiCall {
        api.updateMemory(
            id,
            UpdateMemoryRequest(
                title = m.title.trim(),
                description = m.description.trim(),
                takenDate = m.takenDate.orEmpty(),
                visibility = m.visibility.api,
                taggedProfileIds = m.taggedProfileIds,
                allowedUserIds = if (m.visibility == Visibility.SELECTED) m.allowedUserIds else emptyList(),
            ),
        )
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun delete(id: String): Result<Unit> = apiCall {
        val res = api.deleteMemory(id)
        if (!res.isSuccessful) throw retrofit2.HttpException(res)
    }.onSuccess { _changes.tryEmit(Unit) }

    /**
     * Saves the original photo to the phone's gallery (Pictures/Family Vault).
     * Downloaded through the signed-in client so permissions are checked and expired logins refresh.
     */
    suspend fun saveToGallery(memory: MemoryDto): Result<Unit> = apiCall {
        withContext(Dispatchers.IO) {
            val response = http.newCall(Request.Builder().url(ApiUrls.memoryImage(memory.id)).build()).execute()
            response.use { r ->
                if (!r.isSuccessful) throw AppError("Couldn't download this photo. Please try again.")
                val body = r.body ?: throw AppError("Couldn't download this photo. Please try again.")
                val mime = r.header("Content-Type") ?: "image/jpeg"
                val ext = when { "png" in mime -> "png"; "webp" in mime -> "webp"; "heic" in mime -> "heic"; else -> "jpg" }
                val safeTitle = memory.title.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "Family photo" }.take(60)
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "$safeTitle.$ext")
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Family Vault")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw AppError("Couldn't save to your gallery.")
                try {
                    resolver.openOutputStream(uri)?.use { out -> body.byteStream().copyTo(out) }
                        ?: throw AppError("Couldn't save to your gallery.")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
            }
        }
    }

    suspend fun upload(memory: NewMemory, onProgress: (Float) -> Unit): Result<MemoryDto> = apiCall {
        val fields = buildMap {
            put("title", textPart(memory.title.trim()))
            put("takenDate", textPart(memory.takenDate.orEmpty()))
            put("description", textPart(memory.description.trim()))
            put("visibility", textPart(memory.visibility.api))
            put("taggedProfileIds", textPart(json.encodeToString(memory.taggedProfileIds)))
            if (memory.visibility == Visibility.SELECTED) {
                put("allowedUserIds", textPart(json.encodeToString(memory.allowedUserIds)))
            }
        }
        api.createMemory(families.requireFamilyId(), fields, photoPart(context.contentResolver, memory.photo, "photo", onProgress))
    }.onSuccess { _changes.tryEmit(Unit) }
}
