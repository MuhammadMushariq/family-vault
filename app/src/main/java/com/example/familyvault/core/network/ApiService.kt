package com.example.familyvault.core.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.HTTP
import retrofit2.http.PATCH
import retrofit2.http.PUT
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.PartMap
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {
    // Auth
    @POST("auth/register") suspend fun register(@Body body: RegisterRequest): AuthResponse
    @POST("auth/login") suspend fun login(@Body body: LoginRequest): AuthResponse
    @POST("auth/logout") suspend fun logout(@Body body: LogoutRequest): Response<Unit>
    @POST("auth/forgot-password") suspend fun forgotPassword(@Body body: ForgotPasswordRequest): MessageDto
    @GET("auth/me") suspend fun me(): MeResponse

    // Families
    @Multipart
    @POST("families")
    suspend fun createFamily(@PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>, @Part cover: MultipartBody.Part?): FamilyDto

    @POST("families/join") suspend fun joinFamily(@Body body: JoinRequest): FamilyDto
    @GET("families/{id}") suspend fun family(@Path("id") id: String): FamilyDto
    @GET("families/{id}/invite") suspend fun invite(@Path("id") id: String): InviteDto
    @GET("families/{id}/members") suspend fun members(@Path("id") id: String): List<MemberDto>

    // Family settings & membership (Phase 6)
    @GET("families") suspend fun families(): List<FamilyDto>
    @PATCH("families/{id}") suspend fun updateFamily(@Path("id") id: String, @Body body: UpdateFamilyRequest): FamilyDto
    @Multipart
    @PUT("families/{id}/cover") suspend fun setFamilyCover(@Path("id") id: String, @Part cover: MultipartBody.Part): FamilyDto
    @DELETE("families/{id}/cover") suspend fun removeFamilyCover(@Path("id") id: String): FamilyDto
    @POST("families/{id}/invite/regenerate") suspend fun regenerateInvite(@Path("id") id: String): InviteDto
    @DELETE("families/{id}/members/{memberId}") suspend fun removeMember(@Path("id") id: String, @Path("memberId") memberId: String): Response<Unit>
    @POST("families/{id}/leave") suspend fun leaveFamily(@Path("id") id: String): Response<Unit>
    @HTTP(method = "DELETE", path = "families/{id}", hasBody = true)
    suspend fun deleteFamily(@Path("id") id: String, @Body body: DeleteFamilyRequest): Response<Unit>

    // Activity & search
    @GET("families/{id}/activity") suspend fun activity(@Path("id") id: String, @Query("before") before: String?, @Query("limit") limit: Int = 40): ActivityPage
    @GET("families/{id}/activity/unseen-count") suspend fun unseenActivity(@Path("id") id: String): CountDto
    @POST("families/{id}/activity/seen") suspend fun markActivitySeen(@Path("id") id: String): Response<Unit>
    @GET("families/{id}/search") suspend fun search(@Path("id") id: String, @Query("q") q: String): SearchResultsDto

    // My account
    @PATCH("auth/me") suspend fun updateMe(@Body body: UpdateMeRequest): UserResponse
    @POST("auth/change-password") suspend fun changePassword(@Body body: ChangePasswordRequest): TokensResponse
    @POST("auth/sign-out-others") suspend fun signOutOthers(): TokensResponse

    // People
    @GET("families/{id}/profiles")
    suspend fun profiles(@Path("id") familyId: String, @Query("q") query: String?): List<ProfileDto>

    @Multipart
    @POST("families/{id}/profiles")
    suspend fun createProfile(
        @Path("id") familyId: String,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
        @Part photo: MultipartBody.Part?,
    ): ProfileDto

    @GET("profiles/{id}") suspend fun profile(@Path("id") id: String): ProfileDetailDto

    @Multipart
    @PATCH("profiles/{id}")
    suspend fun updateProfile(
        @Path("id") id: String,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
        @Part photo: MultipartBody.Part?,
    ): ProfileDto

    @POST("profiles/{id}/claim") suspend fun claimProfile(@Path("id") id: String): ProfileDto
    @POST("profiles/{id}/unclaim") suspend fun unclaimProfile(@Path("id") id: String): ProfileDto

    // Family tree
    @GET("families/{id}/tree") suspend fun tree(@Path("id") familyId: String): TreeDto

    @Multipart
    @POST("profiles/{id}/relatives")
    suspend fun addRelative(
        @Path("id") profileId: String,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
        @Part photo: MultipartBody.Part?,
    ): ProfileDto

    @DELETE("relationships/{id}") suspend fun deleteRelationship(@Path("id") id: String): Response<Unit>

    // Voice & stories
    @GET("families/{id}/recordings")
    suspend fun recordings(
        @Path("id") familyId: String,
        @Query("category") category: String?,
        @Query("speakerId") speakerId: String?,
        @Query("q") query: String?,
        @Query("cursor") cursor: String?,
        @Query("limit") limit: Int,
    ): RecordingPage

    @Multipart
    @POST("families/{id}/recordings")
    suspend fun createRecording(
        @Path("id") familyId: String,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
        @Part audio: MultipartBody.Part,
    ): RecordingDto

    @GET("recordings/{id}") suspend fun recording(@Path("id") id: String): RecordingDto
    @PATCH("recordings/{id}") suspend fun updateRecording(@Path("id") id: String, @Body body: UpdateRecordingRequest): RecordingDto
    @DELETE("recordings/{id}") suspend fun deleteRecording(@Path("id") id: String): Response<Unit>

    // Document vault
    @GET("families/{id}/documents")
    suspend fun documents(
        @Path("id") familyId: String,
        @Query("category") category: String?,
        @Query("personId") personId: String?,
        @Query("q") query: String?,
        @Query("limit") limit: Int?,
    ): DocumentList

    @Multipart
    @POST("families/{id}/documents")
    suspend fun uploadDocument(
        @Path("id") familyId: String,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
        @Part file: MultipartBody.Part,
    ): DocumentDto

    @GET("documents/{id}") suspend fun document(@Path("id") id: String): DocumentDto
    @PATCH("documents/{id}") suspend fun updateDocument(@Path("id") id: String, @Body body: UpdateDocumentRequest): DocumentDto

    @Multipart
    @POST("documents/{id}/versions")
    suspend fun replaceDocumentFile(@Path("id") id: String, @Part file: MultipartBody.Part): DocumentDto

    @DELETE("documents/{id}") suspend fun deleteDocument(@Path("id") id: String): Response<Unit>

    // Family recipes
    @GET("families/{id}/recipes")
    suspend fun recipes(
        @Path("id") familyId: String,
        @Query("category") category: String?,
        @Query("saved") saved: Boolean?,
        @Query("q") query: String?,
    ): RecipeList

    @Multipart
    @POST("families/{id}/recipes")
    suspend fun createRecipe(
        @Path("id") familyId: String,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
        @Part photo: MultipartBody.Part?,
    ): RecipeDto

    @GET("recipes/{id}") suspend fun recipe(@Path("id") id: String): RecipeDto

    @Multipart
    @PATCH("recipes/{id}")
    suspend fun updateRecipe(
        @Path("id") id: String,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
        @Part photo: MultipartBody.Part?,
    ): RecipeDto

    @DELETE("recipes/{id}") suspend fun deleteRecipe(@Path("id") id: String): Response<Unit>
    @PUT("recipes/{id}/bookmark") suspend fun saveRecipe(@Path("id") id: String): SavedDto
    @DELETE("recipes/{id}/bookmark") suspend fun unsaveRecipe(@Path("id") id: String): SavedDto

    // Memories
    @GET("memories/{id}") suspend fun memory(@Path("id") id: String): MemoryDto
    @PATCH("memories/{id}") suspend fun updateMemory(@Path("id") id: String, @Body body: UpdateMemoryRequest): MemoryDto
    @DELETE("memories/{id}") suspend fun deleteMemory(@Path("id") id: String): Response<Unit>
    @GET("families/{id}/memories")
    suspend fun memories(@Path("id") familyId: String, @Query("cursor") cursor: String?, @Query("limit") limit: Int): MemoryPage

    @Multipart
    @POST("families/{id}/memories")
    suspend fun createMemory(
        @Path("id") familyId: String,
        @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>,
        @Part photo: MultipartBody.Part,
    ): MemoryDto
}

/** Separate, unauthenticated API used only by the token refresher (avoids a dependency cycle). */
interface RefreshApi {
    @POST("auth/refresh") fun refresh(@Body body: RefreshRequest): Call<TokensDto>
}
