package com.example.familyvault.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.familyvault.core.network.ApiService
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.AppError
import com.example.familyvault.core.network.DocumentDto
import com.example.familyvault.core.network.DocumentList
import com.example.familyvault.core.network.UpdateDocumentRequest
import com.example.familyvault.core.network.apiCall
import com.example.familyvault.core.util.UriRequestBody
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
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

const val MAX_DOCUMENT_BYTES = 25L * 1024 * 1024

/** The shelves of the document vault. */
enum class DocumentCategory(val label: String, val hint: String) {
    IDENTITY("Identity", "Birth certificates, passports, ID cards"),
    EDUCATION("Education", "Degrees, certificates, school records"),
    PROPERTY("Property", "Deeds, land records, house papers"),
    MARRIAGE("Marriage", "Nikahnamas, marriage certificates"),
    MEDICAL("Medical", "Reports, prescriptions, vaccination cards"),
    FINANCIAL("Financial", "Bank papers, insurance, wills"),
    OTHER("Other", "Letters and other family records");

    companion object {
        fun from(api: String?) = entries.firstOrNull { it.name == api } ?: OTHER
    }
}

/** What kind of file it is, for the coloured badge and for how it can be previewed. */
enum class FileKind(val badge: String) {
    PDF("PDF"), IMAGE("Photo"), WORD("Word"), EXCEL("Excel"), OTHER("File");

    companion object {
        fun of(mime: String): FileKind = when {
            mime == "application/pdf" -> PDF
            mime.startsWith("image/") -> IMAGE
            mime.contains("wordprocessingml") -> WORD
            mime.contains("spreadsheetml") -> EXCEL
            else -> OTHER
        }
    }
}

fun extensionFor(mime: String) = when (FileKind.of(mime)) {
    FileKind.PDF -> "pdf"
    FileKind.WORD -> "docx"
    FileKind.EXCEL -> "xlsx"
    FileKind.IMAGE -> when (mime) { "image/png" -> "png"; "image/webp" -> "webp"; "image/heic" -> "heic"; else -> "jpg" }
    FileKind.OTHER -> "bin"
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes bytes"
}

/** A file picked from the phone or taken with the camera, ready to upload. */
data class PickedFile(val uri: Uri, val name: String, val sizeBytes: Long, val mimeType: String)

data class NewDocument(
    val file: PickedFile,
    val title: String,
    val category: DocumentCategory,
    val personProfileId: String?,
    val documentDate: String?,
    val expiryDate: String?,
    val description: String,
    val visibility: Visibility,
    val allowedUserIds: List<String>,
)

data class DocumentEdit(
    val title: String,
    val category: DocumentCategory,
    val personProfileId: String?,
    val documentDate: String?,
    val expiryDate: String?,
    val description: String,
    val visibility: Visibility,
    val allowedUserIds: List<String>,
)

@Singleton
class DocumentRepository @Inject constructor(
    private val api: ApiService,
    private val families: FamilyRepository,
    private val json: Json,
    private val http: OkHttpClient,
    @ApplicationContext private val context: Context,
) {
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits after a document is uploaded, edited, replaced or deleted. */
    val changes: SharedFlow<Unit> = _changes

    private val authority get() = "${context.packageName}.files"

    suspend fun list(category: DocumentCategory? = null, personId: String? = null, query: String? = null, limit: Int? = null): Result<DocumentList> = apiCall {
        api.documents(families.requireFamilyId(), category?.name, personId, query?.trim()?.takeIf { it.isNotEmpty() }, limit)
    }

    suspend fun get(id: String): Result<DocumentDto> = apiCall { api.document(id) }

    /** Reads the name, size and type of a file the user picked, and checks the size limit. */
    suspend fun describe(uri: Uri): Result<PickedFile> = apiCall {
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            var name = "document"
            var size = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 && !c.isNull(it) }?.let { name = c.getString(it) }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                }
            }
            if (size > MAX_DOCUMENT_BYTES) throw AppError("That file is too large. Please choose one under 25 MB.", "TOO_LARGE")
            val mime = resolver.getType(uri) ?: guessMime(name)
            PickedFile(uri, name, size, mime)
        }
    }

    /** A fresh place for the camera to save a photo of a paper document. */
    fun newCameraUri(): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, authority, file)
    }

    suspend fun upload(d: NewDocument, onProgress: (Float) -> Unit): Result<DocumentDto> = apiCall {
        val fields = buildMap {
            put("title", textPart(d.title.trim()))
            put("category", textPart(d.category.name))
            put("personProfileId", textPart(d.personProfileId.orEmpty()))
            put("documentDate", textPart(d.documentDate.orEmpty()))
            put("expiryDate", textPart(d.expiryDate.orEmpty()))
            put("description", textPart(d.description.trim()))
            put("visibility", textPart(d.visibility.api))
            if (d.visibility == Visibility.SELECTED) put("allowedUserIds", textPart(json.encodeToString(d.allowedUserIds)))
        }
        api.uploadDocument(families.requireFamilyId(), fields, filePart(context.contentResolver, d.file, onProgress))
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun update(id: String, e: DocumentEdit): Result<DocumentDto> = apiCall {
        api.updateDocument(
            id,
            UpdateDocumentRequest(
                title = e.title.trim(),
                description = e.description.trim(),
                category = e.category.name,
                personProfileId = e.personProfileId.orEmpty(),
                documentDate = e.documentDate.orEmpty(),
                expiryDate = e.expiryDate.orEmpty(),
                visibility = e.visibility.api,
                allowedUserIds = if (e.visibility == Visibility.SELECTED) e.allowedUserIds else null,
            ),
        )
    }.onSuccess { _changes.tryEmit(Unit) }

    /** Only changes who can see it (used by the "Change" button on the details screen). */
    suspend fun setVisibility(id: String, v: Visibility, allowed: List<String>): Result<DocumentDto> = apiCall {
        api.updateDocument(id, UpdateDocumentRequest(visibility = v.api, allowedUserIds = if (v == Visibility.SELECTED) allowed else null))
    }.onSuccess { _changes.tryEmit(Unit) }

    /** Uploads a new version. The old file stays available under "Earlier versions". */
    suspend fun replaceFile(id: String, file: PickedFile, onProgress: (Float) -> Unit): Result<DocumentDto> = apiCall {
        api.replaceDocumentFile(id, filePart(context.contentResolver, file, onProgress))
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun delete(id: String): Result<Unit> = apiCall {
        val res = api.deleteDocument(id)
        if (!res.isSuccessful) throw retrofit2.HttpException(res)
    }.onSuccess { _changes.tryEmit(Unit) }

    /**
     * Downloads the file into the app's private cache (for preview and "Open with").
     * Each version is cached once; nothing is written outside the app unless the user taps "Save to Downloads".
     */
    suspend fun localFile(doc: DocumentDto, version: Int = doc.version, onProgress: (Float) -> Unit = {}): Result<File> = apiCall {
        withContext(Dispatchers.IO) {
            val v = doc.versions.firstOrNull { it.version == version }
            val mime = v?.mimeType ?: doc.mimeType
            val size = v?.sizeBytes ?: doc.sizeBytes
            val dir = File(context.cacheDir, "documents").apply { mkdirs() }
            val target = File(dir, "${doc.id}_v$version.${extensionFor(mime)}")
            if (target.exists() && size > 0 && target.length() == size) return@withContext target
            val tmp = File(dir, "${doc.id}_v$version.part")
            http.newCall(Request.Builder().url(ApiUrls.documentFile(doc.id, version)).build()).execute().use { res ->
                if (!res.isSuccessful) throw AppError("Couldn't load this document. Please try again.")
                val body = res.body ?: throw AppError("Couldn't load this document. Please try again.")
                val total = body.contentLength().takeIf { it > 0 } ?: size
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

    /** An intent that opens the file in another app (PDF reader, Word, Gallery…). */
    fun openIntent(file: File, mime: String): Intent {
        val uri = FileProvider.getUriForFile(context, authority, file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** Saves a copy into Downloads/Family Vault, where the phone's Files app can find it. */
    suspend fun saveToDownloads(doc: DocumentDto, version: Int = doc.version): Result<String> = apiCall {
        val file = localFile(doc, version).getOrThrow()
        val mime = doc.versions.firstOrNull { it.version == version }?.mimeType ?: doc.mimeType
        withContext(Dispatchers.IO) {
            val safe = doc.title.replace(Regex("""[\\/:*?"<>|]"""), " ").trim().ifEmpty { "Family document" }.take(80)
            val name = "$safe${if (version != doc.version) " (v$version)" else ""}.${extensionFor(mime)}"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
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
            name
        }
    }

    private fun filePart(resolver: ContentResolver, f: PickedFile, onProgress: (Float) -> Unit): MultipartBody.Part =
        MultipartBody.Part.createFormData("file", f.name, UriRequestBody(resolver, f.uri, f.mimeType.toMediaTypeOrNull(), f.sizeBytes, onProgress))

    private fun guessMime(name: String) = when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "heic", "heif" -> "image/heic"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        else -> "application/octet-stream"
    }
}

// ------------------------------------------------------------------ Expiry dates

/** Expiry dates are full dates, usually in the future: "19/08/2031" or "2031-08-19". */
object ExpiryDate {
    private val display = DateTimeFormatter.ofPattern("d MMM yyyy")

    fun parse(input: String): PartialResult {
        val t = input.trim()
        if (t.isEmpty()) return PartialResult.Ok(null)
        val p = t.split('/', '-', '.', ' ').filter { it.isNotBlank() }
        if (p.size != 3 || p.any { s -> s.any { !it.isDigit() } }) return PartialResult.Invalid("Type the full date, like 19/08/2031.")
        val n = p.map { it.toInt() }
        val date = runCatching {
            if (p[0].length == 4) LocalDate.of(n[0], n[1], n[2]) else LocalDate.of(n[2], n[1], n[0])
        }.getOrNull() ?: return PartialResult.Invalid("That date doesn't exist. Type it like 19/08/2031.")
        if (date.year !in 1900..2200) return PartialResult.Invalid("Please check the year.")
        return PartialResult.Ok(date.toString())
    }

    fun toInput(value: String?): String = value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?.let { "%02d/%02d/%04d".format(it.dayOfMonth, it.monthValue, it.year) }.orEmpty()

    fun display(value: String?): String? = value?.let { runCatching { LocalDate.parse(it).format(display) }.getOrNull() }

    /** "Expired", "Expires in 20 days", or null when it is far away / not set. */
    fun status(value: String?, today: LocalDate = LocalDate.now()): ExpiryStatus? {
        val d = value?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val days = ChronoUnit.DAYS.between(today, d)
        return when {
            days < 0 -> ExpiryStatus("Expired", urgent = true)
            days == 0L -> ExpiryStatus("Expires today", urgent = true)
            days <= 90 -> ExpiryStatus("Expires in $days day${if (days == 1L) "" else "s"}", urgent = true)
            else -> null
        }
    }
}

data class ExpiryStatus(val text: String, val urgent: Boolean)

sealed interface PartialResult {
    data class Ok(val value: String?) : PartialResult
    data class Invalid(val message: String) : PartialResult
}
