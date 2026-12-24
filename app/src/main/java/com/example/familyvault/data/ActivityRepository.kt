package com.example.familyvault.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.example.familyvault.core.network.ActivityPage
import com.example.familyvault.core.network.ApiService
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.AppError
import com.example.familyvault.core.network.SearchResultsDto
import com.example.familyvault.core.network.apiCall
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** Activity ("what's new"), search across the archive, and "download a copy". */
@Singleton
class ActivityRepository @Inject constructor(
    private val api: ApiService,
    private val families: FamilyRepository,
    private val http: OkHttpClient,
    @ApplicationContext private val context: Context,
) {
    private val _seen = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits after Activity is opened, so the "new" badge clears. */
    val seen: SharedFlow<Unit> = _seen

    suspend fun page(before: String? = null): Result<ActivityPage> = apiCall { api.activity(families.requireFamilyId(), before) }

    suspend fun unseenCount(): Result<Int> = apiCall { api.unseenActivity(families.requireFamilyId()).count }

    suspend fun markSeen(): Result<Unit> = apiCall {
        api.markActivitySeen(families.requireFamilyId())
        Unit
    }.onSuccess { _seen.tryEmit(Unit) }

    suspend fun search(query: String): Result<SearchResultsDto> = apiCall { api.search(families.requireFamilyId(), query.trim()) }

    /**
     * Downloads a .zip of everything you can see into Downloads/Family Vault.
     * The size isn't known in advance (it is built while downloading), so progress is reported in bytes.
     */
    suspend fun downloadCopy(familyName: String, onBytes: (Long) -> Unit): Result<String> = apiCall {
        withContext(Dispatchers.IO) {
            val safe = familyName.replace(Regex("""[\\/:*?"<>|]"""), " ").trim().ifEmpty { "Family" }.take(60)
            val name = "$safe - Family Vault ${LocalDate.now()}.zip"
            // Big archives take a while to build: allow a long read timeout for this one call.
            val client = http.newBuilder().readTimeout(5, TimeUnit.MINUTES).callTimeout(0, TimeUnit.MILLISECONDS).build()
            val request = Request.Builder().url(ApiUrls.familyExport(families.requireFamilyId())).build()
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Family Vault")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw AppError("Couldn't save to Downloads.")
            try {
                client.newCall(request).execute().use { res ->
                    if (!res.isSuccessful) throw AppError("Couldn't prepare the download. Please try again.")
                    val body = res.body ?: throw AppError("Couldn't prepare the download. Please try again.")
                    resolver.openOutputStream(uri)?.use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(128 * 1024)
                            var done = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                onBytes(done)
                            }
                        }
                    } ?: throw AppError("Couldn't save to Downloads.")
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                name
            } catch (e: Throwable) {
                resolver.delete(uri, null, null)
                throw e
            }
        }
    }
}
