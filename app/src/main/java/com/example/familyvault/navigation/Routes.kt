package com.example.familyvault.navigation

import kotlinx.serialization.Serializable

// Type-safe navigation destinations.
@Serializable object SplashRoute
@Serializable data class AuthRoute(val startWithRegister: Boolean = false)
@Serializable object FamilySetupRoute
@Serializable object CreateFamilyRoute
@Serializable data class FamilyCreatedRoute(val familyId: String)
@Serializable object JoinFamilyRoute
@Serializable object MainRoute
/** memoryId = null: add a new photo. Otherwise edit that memory's details. */
@Serializable data class UploadMemoryRoute(val memoryId: String? = null)
@Serializable data class MemoryDetailRoute(val memoryId: String)
/** relation is a [com.example.familyvault.data.Relation] name. */
@Serializable data class AddRelativeRoute(val profileId: String, val relation: String)
@Serializable data class PersonEditRoute(val profileId: String? = null)
@Serializable data class PersonProfileRoute(val profileId: String)

// ----- Voice & stories (Phase 3) -----
/** speakerId: pre-select who is speaking (e.g. when recording from someone's profile). */
@Serializable data class RecordStoryRoute(val speakerId: String? = null)
/**
 * New story: filePath + durationSec (+ waveform "12,40,…") from the recorder or an imported file.
 * Editing an existing story: recordingId only.
 */
@Serializable data class SaveStoryRoute(
    val filePath: String? = null,
    val durationSec: Int = 0,
    val waveform: String = "",
    val speakerId: String? = null,
    val recordingId: String? = null,
)
@Serializable data class StoryPlayerRoute(val recordingId: String)

// ----- Family recipes (Phase 4) -----
@Serializable data class RecipeDetailRoute(val recipeId: String)
/** recipeId = null: add a new recipe (contributorId pre-selects whose recipe it is). Otherwise edit that recipe. */
@Serializable data class AddRecipeRoute(val recipeId: String? = null, val contributorId: String? = null)
@Serializable data class CookingModeRoute(val recipeId: String, val startStep: Int = 0)

// ----- Document vault (Phase 5) -----
@Serializable data class DocumentCategoryRoute(val category: String)
@Serializable data class DocumentDetailRoute(val documentId: String)
/** documentId = null: upload a new document (category / personId pre-fill the form). Otherwise edit its details. */
@Serializable data class UploadDocumentRoute(val documentId: String? = null, val category: String? = null, val personId: String? = null)
/** Full-screen view; version = null means the current file. */
@Serializable data class DocumentViewerRoute(val documentId: String, val version: Int? = null)

// ----- Family, activity, search, account (Phase 6) -----
@Serializable object MembersRoute
@Serializable object FamilySettingsRoute
@Serializable object ActivityRoute
@Serializable object SearchRoute
@Serializable object MyAccountRoute
@Serializable object HelpRoute
