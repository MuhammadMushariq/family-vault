package com.example.familyvault.core.network

import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** A failure with a message that is safe and friendly to show to the user. */
class AppError(
    override val message: String,
    val code: String = "",
    val field: String? = null,
    val status: Int = 0,
) : Exception(message)

private val errorJson = Json { ignoreUnknownKeys = true }

fun Throwable.toAppError(): AppError = when (this) {
    is AppError -> this
    is HttpException -> {
        val detail = runCatching {
            response()?.errorBody()?.string()?.let { errorJson.decodeFromString(ErrorBody.serializer(), it).error }
        }.getOrNull()
        AppError(
            message = detail?.message?.takeIf { it.isNotBlank() } ?: when (code()) {
                401 -> "Please log in again."
                404 -> "We couldn't find that. It may have been removed."
                413 -> "That file is too large."
                429 -> "Too many attempts. Please wait a few minutes and try again."
                in 500..599 -> "Something went wrong on our side. Please try again."
                else -> "Something went wrong. Please try again."
            },
            code = detail?.code.orEmpty(),
            field = detail?.field,
            status = code(),
        )
    }
    is IOException -> AppError("Can't reach Family Vault. Check your internet connection and try again.", "NETWORK")
    else -> AppError("Something went wrong. Please try again.", "UNKNOWN")
}

/** Runs an API call and converts any failure into an [AppError]. Never swallows coroutine cancellation. */
suspend fun <T> apiCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e.toAppError())
}
