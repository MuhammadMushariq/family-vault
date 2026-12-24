package com.example.familyvault.data

import com.example.familyvault.core.network.ApiService
import com.example.familyvault.core.network.ChangePasswordRequest
import com.example.familyvault.core.network.UpdateMeRequest
import com.example.familyvault.core.network.UserDto
import com.example.familyvault.core.network.AuthResponse
import com.example.familyvault.core.network.ForgotPasswordRequest
import com.example.familyvault.core.network.LoginRequest
import com.example.familyvault.core.network.LogoutRequest
import com.example.familyvault.core.network.MeResponse
import com.example.familyvault.core.network.RegisterRequest
import com.example.familyvault.core.network.apiCall
import com.example.familyvault.core.session.SessionStore
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val api: ApiService,
    private val session: SessionStore,
) {
    val isLoggedIn get() = session.isLoggedIn
    val userName get() = session.userName

    suspend fun register(name: String, email: String, password: String): Result<AuthResponse> =
        apiCall { api.register(RegisterRequest(name.trim(), email.trim(), password)) }.onSuccess(::store)

    suspend fun login(email: String, password: String): Result<AuthResponse> =
        apiCall { api.login(LoginRequest(email.trim(), password)) }.onSuccess(::store)

    /** Confirms the session is still valid and refreshes the user's family list. */
    suspend fun me(): Result<MeResponse> = apiCall { api.me() }.onSuccess { me ->
        session.saveUser(me.user)
        chooseFamily(me.families.map { it.id })
    }

    suspend fun forgotPassword(email: String): Result<String> =
        apiCall { api.forgotPassword(ForgotPasswordRequest(email.trim())).message }

    suspend fun logout() {
        apiCall { api.logout(LogoutRequest(session.refreshToken)) } // best effort; we log out locally regardless
        session.clear()
    }

    // ---------------------------------------------------------------- My account (Phase 6)

    suspend fun updateName(name: String): Result<UserDto> =
        apiCall { api.updateMe(UpdateMeRequest(name.trim())).user }.onSuccess { session.saveUser(it) }

    /** Other phones and tablets are signed out; this one keeps going with fresh tokens. */
    suspend fun changePassword(current: String, new: String): Result<Unit> = apiCall {
        val t = api.changePassword(ChangePasswordRequest(current, new)).tokens
        session.saveTokens(t.accessToken, t.refreshToken)
    }

    suspend fun signOutOtherDevices(): Result<Unit> = apiCall {
        val t = api.signOutOthers().tokens
        session.saveTokens(t.accessToken, t.refreshToken)
    }

    private fun store(res: AuthResponse) {
        session.saveTokens(res.tokens.accessToken, res.tokens.refreshToken)
        session.saveUser(res.user)
        chooseFamily(res.families.map { it.id })
    }

    /** Keep the open family if the user still belongs to it, otherwise open their first one. */
    private fun chooseFamily(ids: List<String>) {
        if (session.currentFamilyId !in ids) session.currentFamilyId = ids.firstOrNull()
    }
}
