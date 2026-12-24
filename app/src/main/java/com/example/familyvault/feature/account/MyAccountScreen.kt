package com.example.familyvault.feature.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familyvault.core.network.MemberDto
import com.example.familyvault.core.network.UserDto
import com.example.familyvault.data.AuthRepository
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.feature.family.memberPhoto
import com.example.familyvault.feature.stories.ConfirmDialog
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.SecondaryButton
import com.example.familyvault.ui.components.VaultTextField
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountState(
    val user: UserDto? = null,
    val me: MemberDto? = null, // you, in the open family (for your linked person in the tree)
    val loading: Boolean = true,
    val name: String = "",
    val nameError: String? = null,
    val savingName: Boolean = false,
    val current: String = "",
    val new: String = "",
    val confirm: String = "",
    val passwordError: String? = null,
    val savingPassword: Boolean = false,
    val signingOut: Boolean = false,
)

@HiltViewModel
class MyAccountViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val families: FamilyRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(AccountState())
    val state = _state.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            val me = auth.me().getOrNull()
            val member = families.members().getOrNull()?.firstOrNull { it.isYou }
            _state.update { it.copy(user = me?.user, me = member, name = me?.user?.displayName ?: auth.userName, loading = false) }
        }
    }

    fun onName(v: String) = _state.update { it.copy(name = v, nameError = null) }
    fun onCurrent(v: String) = _state.update { it.copy(current = v, passwordError = null) }
    fun onNew(v: String) = _state.update { it.copy(new = v, passwordError = null) }
    fun onConfirm(v: String) = _state.update { it.copy(confirm = v, passwordError = null) }

    fun saveName() {
        val n = _state.value.name
        if (n.isBlank()) { _state.update { it.copy(nameError = "Please enter your name") }; return }
        _state.update { it.copy(savingName = true) }
        viewModelScope.launch {
            auth.updateName(n)
                .onSuccess { u -> _state.update { it.copy(user = u) }; _messages.emit("Your name is now “${u.displayName}”") }
                .onFailure { e -> _state.update { it.copy(nameError = e.message) } }
            _state.update { it.copy(savingName = false) }
        }
    }

    fun changePassword() {
        val s = _state.value
        val error = when {
            s.current.isEmpty() -> "Please enter your current password."
            s.new.length < 8 -> "The new password needs at least 8 characters."
            s.new != s.confirm -> "The two new passwords don't match."
            else -> null
        }
        if (error != null) { _state.update { it.copy(passwordError = error) }; return }
        _state.update { it.copy(savingPassword = true) }
        viewModelScope.launch {
            auth.changePassword(s.current, s.new)
                .onSuccess {
                    _state.update { it.copy(current = "", new = "", confirm = "") }
                    _messages.emit("Password changed. Any other phones or tablets were signed out.")
                }
                .onFailure { e -> _state.update { it.copy(passwordError = e.message) } }
            _state.update { it.copy(savingPassword = false) }
        }
    }

    fun signOutOthers() {
        _state.update { it.copy(signingOut = true) }
        viewModelScope.launch {
            auth.signOutOtherDevices()
                .onSuccess { _messages.emit("Signed out everywhere else. This phone stays signed in.") }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't sign out other devices.") }
            _state.update { it.copy(signingOut = false) }
        }
    }

    fun logout(done: () -> Unit) = viewModelScope.launch { auth.logout(); done() }
}

@Composable
fun MyAccountScreen(onBack: () -> Unit, onOpenPerson: (String) -> Unit, onLoggedOut: () -> Unit, vm: MyAccountViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmSignOut by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(topBar = { VaultTopBar("My account", onBack = onBack) }, snackbarHost = { SnackbarHost(snackbar) }, containerColor = Vault.Cream) { padding ->
        if (s.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            // ---- Who you are
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonAvatar(s.user?.displayName ?: s.name, s.me?.let(::memberPhoto), size = 64.dp, ring = Vault.TealSoft)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(s.user?.displayName ?: s.name, style = MaterialTheme.typography.titleLarge)
                    s.user?.email?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary) }
                }
            }
            val profileId = s.me?.profileId
            Card {
                if (profileId != null) {
                    Surface(onClick = { onOpenPerson(profileId) }, color = Color.Transparent) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.AccountTree, null, tint = Vault.Teal)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("My profile in the family tree", style = MaterialTheme.typography.titleSmall)
                                Text("Photo, dates and life story — anyone in the family can help fill it in.", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                            }
                            Icon(Icons.Filled.ChevronRight, null, tint = Vault.InkMuted)
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.AccountTree, null, tint = Vault.Teal)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Find yourself in the Tree and tap “This is me”. Then your photo shows next to everything you add.",
                            style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
                        )
                    }
                }
            }

            // ---- Name
            SectionLabel("Your name")
            Card {
                VaultTextField(
                    value = s.name, onValueChange = vm::onName, label = "Name the family sees", error = s.nameError, enabled = !s.savingName,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                if (s.name.trim() != s.user?.displayName) {
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("Save name", onClick = vm::saveName, loading = s.savingName, loadingText = "Saving…")
                }
            }

            // ---- Password
            SectionLabel("Password")
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VaultTextField(value = s.current, onValueChange = vm::onCurrent, label = "Current password", enabled = !s.savingPassword,
                        isPassword = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    VaultTextField(value = s.new, onValueChange = vm::onNew, label = "New password", placeholder = "At least 8 characters", enabled = !s.savingPassword,
                        isPassword = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    VaultTextField(value = s.confirm, onValueChange = vm::onConfirm, label = "New password again", enabled = !s.savingPassword,
                        isPassword = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    s.passwordError?.let { InfoNote(it, tone = NoteTone.Error) }
                    PrimaryButton("Change password", onClick = vm::changePassword, loading = s.savingPassword, loadingText = "Changing…", icon = Icons.Outlined.Lock)
                    Text("Changing it signs you out on any other phone or tablet.", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted)
                }
            }

            // ---- Devices
            SectionLabel("Signed-in devices")
            Card {
                Text("Lost a phone, or signed in on someone else's tablet? Sign out everywhere except this phone.", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                Spacer(Modifier.height(12.dp))
                SecondaryButton(if (s.signingOut) "Signing out…" else "Sign out other devices", onClick = { confirmSignOut = true }, icon = Icons.Outlined.Devices, enabled = !s.signingOut)
            }

            SecondaryButton("Log out", onClick = { vm.logout(onLoggedOut) }, icon = Icons.AutoMirrored.Outlined.Logout)
            Spacer(Modifier.height(8.dp))
        }
    }

    if (confirmSignOut) {
        ConfirmDialog(
            title = "Sign out other devices?",
            text = "Any other phone or tablet using your account will need your password to sign in again. This phone stays signed in.",
            confirm = "Sign out others",
            onConfirm = { confirmSignOut = false; vm.signOutOthers() },
            onDismiss = { confirmSignOut = false },
        )
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted)
}
