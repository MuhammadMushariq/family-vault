package com.example.familyvault.core.session

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.familyvault.core.network.UserDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Login session, stored with Android Keystore-backed encryption.
 * Holds tokens, the signed-in user and which family archive is currently open.
 */
@Singleton
class SessionStore @Inject constructor(@ApplicationContext private val context: Context) {

    private val prefs: SharedPreferences by lazy { openPrefs() }

    private fun openPrefs(): SharedPreferences {
        fun create() = EncryptedSharedPreferences.create(
            context,
            FILE,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        return try {
            create()
        } catch (e: Exception) {
            // Keystore keys can be lost (e.g. after a backup restore). Start fresh: the user just logs in again.
            context.deleteSharedPreferences(FILE)
            create()
        }
    }

    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits when the session can no longer be refreshed and the user must log in again. */
    val sessionExpired: SharedFlow<Unit> = _sessionExpired.asSharedFlow()

    val accessToken: String? get() = prefs.getString(KEY_ACCESS, null)
    val refreshToken: String? get() = prefs.getString(KEY_REFRESH, null)
    val isLoggedIn: Boolean get() = refreshToken != null

    val userId: String? get() = prefs.getString(KEY_USER_ID, null)
    val userName: String get() = prefs.getString(KEY_USER_NAME, null).orEmpty()

    var currentFamilyId: String?
        get() = prefs.getString(KEY_FAMILY, null)
        set(value) = prefs.edit { putString(KEY_FAMILY, value) }

    fun saveTokens(access: String, refresh: String) = prefs.edit {
        putString(KEY_ACCESS, access)
        putString(KEY_REFRESH, refresh)
    }

    fun saveUser(user: UserDto) = prefs.edit {
        putString(KEY_USER_ID, user.id)
        putString(KEY_USER_NAME, user.displayName)
    }

    fun clear() = prefs.edit { clear() }

    fun expireSession() {
        clear()
        _sessionExpired.tryEmit(Unit)
    }

    private companion object {
        const val FILE = "family_vault_session"
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_USER_ID = "user_id"
        const val KEY_USER_NAME = "user_name"
        const val KEY_FAMILY = "current_family_id"
    }
}
