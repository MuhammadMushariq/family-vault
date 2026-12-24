package com.example.familyvault.core.network

import kotlinx.serialization.Serializable

// ----- Auth -----
@Serializable data class RegisterRequest(val displayName: String, val email: String, val password: String)
@Serializable data class LoginRequest(val email: String, val password: String)
@Serializable data class RefreshRequest(val refreshToken: String)
@Serializable data class LogoutRequest(val refreshToken: String?)
@Serializable data class ForgotPasswordRequest(val email: String)
@Serializable data class MessageDto(val message: String = "")

@Serializable data class UserDto(val id: String, val email: String, val displayName: String)
@Serializable data class TokensDto(val accessToken: String, val refreshToken: String, val expiresIn: Int = 900)
@Serializable data class AuthResponse(val user: UserDto, val families: List<FamilyDto> = emptyList(), val tokens: TokensDto)
@Serializable data class MeResponse(val user: UserDto, val families: List<FamilyDto> = emptyList())

// ----- Families -----
@Serializable data class JoinRequest(val code: String)

@Serializable
data class FamilyDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val origin: String? = null,
    val hasCover: Boolean = false,
    val updatedAt: String = "",
    val memberCount: Int = 1,
    val inviteCode: String = "",
    val inviteExpiresAt: String = "",
    val isCreator: Boolean = false,
    val createdAt: String = "",
)

@Serializable data class InviteDto(val code: String, val expiresAt: String, val familyName: String)
@Serializable
data class MemberDto(
    val id: String,
    val displayName: String,
    val isYou: Boolean = false,
    /** Started the family: the one person who can remove members or delete the family. Not a role. */
    val isCreator: Boolean = false,
    val joinedAt: String = "",
    /** The person in the tree this member said "This is me" to, if any. */
    val profileId: String? = null,
    val hasPhoto: Boolean = false,
    val photoVersion: String? = null,
)

// ----- People (family tree profiles) -----
@Serializable
data class ProfileDto(
    val id: String,
    val familyId: String,
    val fullName: String,
    val gender: String? = null,
    val birthDate: String? = null,
    val deathDate: String? = null,
    val isDeceased: Boolean = false,
    val birthplace: String? = null,
    val biography: String? = null,
    val hasPhoto: Boolean = false,
    val isYou: Boolean = false,
    val isClaimed: Boolean = false,
    val taggedCount: Int = 0,
    val updatedAt: String = "",
)

@Serializable data class TaggedMemoryDto(val id: String, val title: String, val takenDate: String? = null)

@Serializable
data class ProfileDetailDto(
    val id: String,
    val familyId: String,
    val fullName: String,
    val gender: String? = null,
    val birthDate: String? = null,
    val deathDate: String? = null,
    val isDeceased: Boolean = false,
    val birthplace: String? = null,
    val biography: String? = null,
    val hasPhoto: Boolean = false,
    val isYou: Boolean = false,
    val isClaimed: Boolean = false,
    val taggedCount: Int = 0,
    val updatedAt: String = "",
    val family: FamilyLinksDto = FamilyLinksDto(),
    val voiceStories: List<VoiceStoryRefDto> = emptyList(),
    val recipes: List<RecipeRefDto> = emptyList(),
    val documents: List<DocumentRefDto> = emptyList(),
    val addedBy: String? = null,
    val lastEditedBy: String? = null,
    val taggedMemories: List<TaggedMemoryDto> = emptyList(),
) {
    fun toProfile() = ProfileDto(id, familyId, fullName, gender, birthDate, deathDate, isDeceased, birthplace, biography, hasPhoto, isYou, isClaimed, taggedCount, updatedAt)
}

/** A relative shown in a profile's Family section. relationshipId is null for siblings (they're linked through parents). */
@Serializable
data class RelativeDto(
    val id: String,
    val fullName: String,
    val hasPhoto: Boolean = false,
    val birthDate: String? = null,
    val deathDate: String? = null,
    val isDeceased: Boolean = false,
    val isYou: Boolean = false,
    val updatedAt: String = "",
    val relationshipId: String? = null,
)

@Serializable
data class FamilyLinksDto(
    val parents: List<RelativeDto> = emptyList(),
    val spouses: List<RelativeDto> = emptyList(),
    val children: List<RelativeDto> = emptyList(),
    val siblings: List<RelativeDto> = emptyList(),
)

// ----- Family tree -----
@Serializable data class RelationshipDto(val id: String, val type: String, val fromId: String, val toId: String)
@Serializable data class TreeDto(val people: List<ProfileDto> = emptyList(), val relationships: List<RelationshipDto> = emptyList())

// ----- Memories -----
@Serializable data class AddedByDto(val id: String, val displayName: String)
@Serializable data class TaggedPersonDto(val id: String, val fullName: String, val hasPhoto: Boolean = false)

@Serializable
data class MemoryDto(
    val id: String,
    val familyId: String,
    val title: String,
    val description: String? = null,
    val takenDate: String? = null,
    val visibility: String = "FAMILY",
    val allowedUserIds: List<String> = emptyList(),
    val addedBy: AddedByDto,
    val isMine: Boolean = false,
    val canEdit: Boolean = false,
    val createdAt: String = "",
    val tagged: List<TaggedPersonDto> = emptyList(),
)

@Serializable
data class UpdateMemoryRequest(
    val title: String,
    val description: String,
    val takenDate: String,
    val visibility: String,
    val taggedProfileIds: List<String>,
    val allowedUserIds: List<String>,
)

@Serializable data class MemoryPage(val items: List<MemoryDto>, val nextCursor: String? = null, val total: Int? = null)

@Serializable data class ErrorBody(val error: ErrorDetail? = null)
@Serializable data class ErrorDetail(val code: String = "", val message: String = "", val field: String? = null)

// ----- Voice & stories (Phase 3) -----
@Serializable
data class VoiceStoryRefDto(
    val id: String,
    val title: String,
    val durationSec: Int = 0,
    val category: String? = null,
    val recordedDate: String? = null,
)

@Serializable
data class SpeakerDto(
    val id: String,
    val fullName: String,
    val hasPhoto: Boolean = false,
    val updatedAt: String = "",
    val birthDate: String? = null,
    val deathDate: String? = null,
    val isDeceased: Boolean = false,
)

@Serializable
data class RecordingDto(
    val id: String,
    val familyId: String,
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val speaker: SpeakerDto? = null,
    val recordedDate: String? = null,
    val location: String? = null,
    val transcript: String? = null,
    val durationSec: Int = 0,
    val waveform: List<Int> = emptyList(),
    val sizeBytes: Long = 0,
    val visibility: String = "FAMILY",
    val allowedUserIds: List<String> = emptyList(),
    val addedBy: AddedByDto,
    val isMine: Boolean = false,
    val canEdit: Boolean = false,
    val createdAt: String = "",
)

@Serializable
data class RecordingPage(
    val items: List<RecordingDto>,
    val nextCursor: String? = null,
    val categoryCounts: Map<String, Int>? = null,
)

/** Every field is optional: only the ones that are set get changed. "" clears a value. */
@Serializable
data class UpdateRecordingRequest(
    val title: String? = null,
    val description: String? = null,
    val category: String? = null,
    val speakerProfileId: String? = null,
    val recordedDate: String? = null,
    val location: String? = null,
    val transcript: String? = null,
    val visibility: String? = null,
    val allowedUserIds: List<String>? = null,
)

// ----- Family recipes (Phase 4) -----
@Serializable
data class ContributorDto(val id: String, val fullName: String, val hasPhoto: Boolean = false, val updatedAt: String = "")

@Serializable data class IngredientDto(val quantity: String? = null, val item: String)

@Serializable
data class RecipeDto(
    val id: String,
    val familyId: String,
    val title: String,
    val category: String? = null,
    val contributor: ContributorDto? = null,
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    val servings: Int? = null,
    val hasPhoto: Boolean = false,
    val updatedAt: String = "",
    val visibility: String = "FAMILY",
    val isSaved: Boolean = false,
    val addedBy: AddedByDto? = null,
    val isMine: Boolean = false,
    val canEdit: Boolean = false,
    // Only filled on the details call:
    val description: String? = null,
    val origin: String? = null,
    val notes: String? = null,
    val ingredients: List<IngredientDto> = emptyList(),
    val steps: List<String> = emptyList(),
    val allowedUserIds: List<String> = emptyList(),
    val createdAt: String = "",
)

@Serializable
data class RecipeList(
    val items: List<RecipeDto> = emptyList(),
    val categoryCounts: Map<String, Int> = emptyMap(),
    val savedCount: Int = 0,
)

@Serializable data class SavedDto(val isSaved: Boolean)

/** A recipe listed on a person's profile. */
@Serializable
data class RecipeRefDto(val id: String, val title: String, val category: String? = null, val hasPhoto: Boolean = false, val updatedAt: String = "")

// ----- Document vault (Phase 5) -----
@Serializable
data class DocumentVersionDto(
    val version: Int,
    val mimeType: String,
    val sizeBytes: Long,
    val originalName: String? = null,
    val uploadedBy: String = "",
    val createdAt: String = "",
)

@Serializable
data class DocumentDto(
    val id: String,
    val familyId: String,
    val title: String,
    val category: String = "OTHER",
    val person: ContributorDto? = null,
    val documentDate: String? = null,
    val expiryDate: String? = null,
    val visibility: String = "ONLY_ME",
    val sharedWithCount: Int? = null,
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0,
    val version: Int = 1,
    val addedBy: AddedByDto? = null,
    val isMine: Boolean = false,
    val canEdit: Boolean = false,
    val createdAt: String = "",
    val updatedAt: String = "",
    // Only on the details call:
    val description: String? = null,
    val allowedUserIds: List<String> = emptyList(),
    val versions: List<DocumentVersionDto> = emptyList(),
)

@Serializable
data class DocumentList(
    val items: List<DocumentDto> = emptyList(),
    val categoryCounts: Map<String, Int> = emptyMap(),
    val total: Int = 0,
)

/** Edit a document's details (not its file). Null fields are left unchanged; "" clears. */
@Serializable
data class UpdateDocumentRequest(
    val title: String? = null,
    val description: String? = null,
    val category: String? = null,
    val personProfileId: String? = null,
    val documentDate: String? = null,
    val expiryDate: String? = null,
    val visibility: String? = null,
    val allowedUserIds: List<String>? = null,
)

/** A document listed on a person's profile. */
@Serializable
data class DocumentRefDto(
    val id: String,
    val title: String,
    val category: String = "OTHER",
    val visibility: String = "ONLY_ME",
    val documentDate: String? = null,
    val expiryDate: String? = null,
)

// ----- Family settings, activity, search, account (Phase 6) -----
@Serializable data class UpdateFamilyRequest(val name: String? = null, val description: String? = null, val origin: String? = null)
@Serializable data class DeleteFamilyRequest(val confirmName: String)

@Serializable
data class ActivityItemDto(
    val type: String,
    val targetId: String,
    val title: String,
    val actorId: String,
    val actorName: String,
    val at: String,
    val isNew: Boolean = false,
)

@Serializable data class ActivityPage(val items: List<ActivityItemDto> = emptyList(), val lastSeenAt: String? = null)
@Serializable data class CountDto(val count: Int = 0)

@Serializable
data class SearchHitDto(val id: String, val title: String, val subtitle: String? = null, val hasPhoto: Boolean = false, val version: String? = null)

@Serializable
data class SearchResultsDto(
    val query: String = "",
    val people: List<SearchHitDto> = emptyList(),
    val memories: List<SearchHitDto> = emptyList(),
    val stories: List<SearchHitDto> = emptyList(),
    val recipes: List<SearchHitDto> = emptyList(),
    val documents: List<SearchHitDto> = emptyList(),
) {
    val isEmpty get() = people.isEmpty() && memories.isEmpty() && stories.isEmpty() && recipes.isEmpty() && documents.isEmpty()
}

@Serializable data class UpdateMeRequest(val displayName: String)
@Serializable data class UserResponse(val user: UserDto)
@Serializable data class ChangePasswordRequest(val currentPassword: String, val newPassword: String)
@Serializable data class TokensResponse(val tokens: TokensDto)
