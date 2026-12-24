package com.example.familyvault.data

import android.content.Context
import android.net.Uri
import com.example.familyvault.core.network.ApiService
import com.example.familyvault.core.network.AppError
import com.example.familyvault.core.network.DeleteFamilyRequest
import com.example.familyvault.core.network.UpdateFamilyRequest
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import com.example.familyvault.core.network.FamilyDto
import com.example.familyvault.core.network.InviteDto
import com.example.familyvault.core.network.JoinRequest
import com.example.familyvault.core.network.MemberDto
import com.example.familyvault.core.network.apiCall
import com.example.familyvault.core.session.SessionStore
import com.example.familyvault.core.util.photoPart
import com.example.familyvault.core.util.textPart
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FamilyRepository @Inject constructor(
    private val api: ApiService,
    private val session: SessionStore,
    @ApplicationContext private val context: Context,
) {
    val currentFamilyId: String? get() = session.currentFamilyId

    fun requireFamilyId(): String =
        session.currentFamilyId ?: throw AppError("Please choose a family first.", "NO_FAMILY")

    suspend fun create(name: String, description: String, cover: Uri?): Result<FamilyDto> = apiCall {
        val fields = buildMap {
            put("name", textPart(name.trim()))
            if (description.isNotBlank()) put("description", textPart(description.trim()))
        }
        api.createFamily(fields, cover?.let { photoPart(context.contentResolver, it, "cover") })
    }.onSuccess { session.currentFamilyId = it.id }

    suspend fun join(code: String): Result<FamilyDto> =
        apiCall { api.joinFamily(JoinRequest(code.trim())) }.onSuccess { session.currentFamilyId = it.id }

    suspend fun current(): Result<FamilyDto> = apiCall { api.family(requireFamilyId()) }

    suspend fun invite(familyId: String = requireFamilyId()): Result<InviteDto> = apiCall { api.invite(familyId) }

    suspend fun members(): Result<List<MemberDto>> = apiCall { api.members(requireFamilyId()) }

    // ---------------------------------------------------------------- Phase 6

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits when the open family's name, cover or members change (the header refreshes). */
    val changes: SharedFlow<Unit> = _changes

    /** All families you belong to (for "Switch family"). */
    suspend fun list(): Result<List<FamilyDto>> = apiCall { api.families() }

    /** Opens another family. The caller restarts the main screen so everything reloads. */
    fun switchTo(familyId: String) { session.currentFamilyId = familyId }

    suspend fun update(name: String, description: String, origin: String): Result<FamilyDto> = apiCall {
        api.updateFamily(requireFamilyId(), UpdateFamilyRequest(name.trim(), description.trim(), origin.trim()))
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun setCover(uri: Uri): Result<FamilyDto> = apiCall {
        api.setFamilyCover(requireFamilyId(), photoPart(context.contentResolver, uri, "cover"))
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun removeCover(): Result<FamilyDto> = apiCall { api.removeFamilyCover(requireFamilyId()) }.onSuccess { _changes.tryEmit(Unit) }

    /** A new code now; the old one stops working straight away. */
    suspend fun regenerateInvite(): Result<InviteDto> = apiCall { api.regenerateInvite(requireFamilyId()) }

    suspend fun removeMember(userId: String): Result<Unit> = apiCall {
        val res = api.removeMember(requireFamilyId(), userId)
        if (!res.isSuccessful) throw retrofit2.HttpException(res)
    }.onSuccess { _changes.tryEmit(Unit) }

    /** Leave the open family. Returns the family to open next, or null when you have none left. */
    suspend fun leave(): Result<String?> = apiCall {
        val res = api.leaveFamily(requireFamilyId())
        if (!res.isSuccessful) throw retrofit2.HttpException(res)
    }.mapCatching { openNextFamily() }

    /** Delete the open family (only its starter can). Returns the family to open next, or null. */
    suspend fun delete(confirmName: String): Result<String?> = apiCall {
        val res = api.deleteFamily(requireFamilyId(), DeleteFamilyRequest(confirmName))
        if (!res.isSuccessful) throw retrofit2.HttpException(res)
    }.mapCatching { openNextFamily() }

    private suspend fun openNextFamily(): String? {
        val next = runCatching { api.families() }.getOrDefault(emptyList()).firstOrNull()?.id
        session.currentFamilyId = next
        return next
    }
}
