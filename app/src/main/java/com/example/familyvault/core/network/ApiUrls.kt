package com.example.familyvault.core.network

import com.example.familyvault.BuildConfig

/** Image URLs. Every one of these goes through the backend's permission checks (see AuthInterceptor). */
object ApiUrls {
    private val base = BuildConfig.API_BASE_URL.trimEnd('/')
    fun memoryImage(memoryId: String) = "$base/memories/$memoryId/image"
    // `v` busts the image cache after the photo is changed.
    fun profilePhoto(profileId: String, version: String = "") = "$base/profiles/$profileId/photo?v=$version"
    fun familyCover(familyId: String, version: String = "") = "$base/families/$familyId/cover?v=$version"
    fun recordingAudio(recordingId: String) = "$base/recordings/$recordingId/audio"
    fun familyExport(familyId: String) = "$base/families/$familyId/export"
    /** The document's file; [version] = null means the current version. */
    fun documentFile(documentId: String, version: Int? = null) =
        "$base/documents/$documentId/file" + (version?.let { "?version=$it" } ?: "")
    fun recipePhoto(recipeId: String, version: String = "") = "$base/recipes/$recipeId/photo?v=$version"
}
