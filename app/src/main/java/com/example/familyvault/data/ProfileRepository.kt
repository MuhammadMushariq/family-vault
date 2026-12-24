package com.example.familyvault.data

import android.content.Context
import android.net.Uri
import com.example.familyvault.core.network.ApiService
import com.example.familyvault.core.network.ProfileDetailDto
import com.example.familyvault.core.network.ProfileDto
import com.example.familyvault.core.network.TreeDto
import com.example.familyvault.core.network.apiCall
import com.example.familyvault.core.util.photoPart
import com.example.familyvault.core.util.textPart
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/** What the Add/Edit Person form sends. Dates are already in partial-date form ("1942", "1942-08-14") or null. */
data class PersonInput(
    val fullName: String,
    val gender: String?,
    val birthDate: String?,
    val isDeceased: Boolean,
    val deathDate: String?,
    val birthplace: String,
    val biography: String,
)

enum class Relation(val label: String) { PARENT("parent"), CHILD("child"), SPOUSE("husband or wife"), SIBLING("brother or sister") }

@Singleton
class ProfileRepository @Inject constructor(
    private val api: ApiService,
    private val families: FamilyRepository,
    @ApplicationContext private val context: Context,
) {
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits after any person is added or edited, so open lists can reload. */
    val changes: SharedFlow<Unit> = _changes

    suspend fun list(query: String? = null): Result<List<ProfileDto>> =
        apiCall { api.profiles(families.requireFamilyId(), query?.trim()?.takeIf { it.isNotEmpty() }) }

    suspend fun get(id: String): Result<ProfileDetailDto> = apiCall { api.profile(id) }

    suspend fun create(input: PersonInput, photo: Uri?): Result<ProfileDto> = apiCall {
        api.createProfile(families.requireFamilyId(), fields(input), photo?.let { photoPart(context.contentResolver, it, "photo") })
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun update(id: String, input: PersonInput, photo: Uri?): Result<ProfileDto> = apiCall {
        api.updateProfile(id, fields(input), photo?.let { photoPart(context.contentResolver, it, "photo") })
    }.onSuccess { _changes.tryEmit(Unit) }

    // ---------- Family tree ----------

    suspend fun tree(): Result<TreeDto> = apiCall { api.tree(families.requireFamilyId()) }

    /**
     * Adds a relative to [anchorId]. Either [existingId] (someone already in the family)
     * or [newPerson] (created at the same time). [otherParentId] is only used for CHILD.
     */
    suspend fun addRelative(
        anchorId: String,
        relation: Relation,
        existingId: String?,
        newPerson: PersonInput?,
        photo: Uri?,
        otherParentId: String?,
    ): Result<ProfileDto> = apiCall {
        val parts = buildMap {
            put("relation", textPart(relation.name))
            if (existingId != null) put("existingProfileId", textPart(existingId))
            if (otherParentId != null) put("otherParentId", textPart(otherParentId))
            if (newPerson != null && existingId == null) putAll(fields(newPerson))
        }
        api.addRelative(anchorId, parts, if (existingId == null) photo?.let { photoPart(context.contentResolver, it, "photo") } else null)
    }.onSuccess { _changes.tryEmit(Unit) }

    suspend fun removeLink(relationshipId: String): Result<Unit> =
        apiCall {
            val res = api.deleteRelationship(relationshipId)
            if (!res.isSuccessful) throw retrofit2.HttpException(res)
        }.onSuccess { _changes.tryEmit(Unit) }

    /** "This is me" — links this person in the tree to your account. */
    suspend fun setIsMe(profileId: String, isMe: Boolean): Result<ProfileDto> =
        apiCall { if (isMe) api.claimProfile(profileId) else api.unclaimProfile(profileId) }.onSuccess { _changes.tryEmit(Unit) }

    // Empty strings clear a field on the server.
    private fun fields(p: PersonInput) = mapOf(
        "fullName" to textPart(p.fullName.trim()),
        "gender" to textPart(p.gender.orEmpty()),
        "birthDate" to textPart(p.birthDate.orEmpty()),
        "isDeceased" to textPart(p.isDeceased.toString()),
        "deathDate" to textPart(if (p.isDeceased) p.deathDate.orEmpty() else ""),
        "birthplace" to textPart(p.birthplace.trim()),
        "biography" to textPart(p.biography.trim()),
    )
}
