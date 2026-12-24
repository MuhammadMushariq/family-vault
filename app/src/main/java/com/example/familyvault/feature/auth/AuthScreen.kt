package com.example.familyvault.feature.auth

import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familyvault.core.network.AppError
import com.example.familyvault.data.AuthRepository
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.VaultLogo
import com.example.familyvault.ui.components.VaultTextField
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ------------------------------------------------------------------ State

data class AuthUiState(
    val isRegister: Boolean = false,
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirm: String = "",
    val nameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmError: String? = null,
    val formError: String? = null,
    val loading: Boolean = false,
    // Forgot password dialog
    val showForgot: Boolean = false,
    val forgotEmail: String = "",
    val forgotError: String? = null,
    val forgotLoading: Boolean = false,
)

sealed interface AuthEvent {
    data class Authenticated(val hasFamily: Boolean) : AuthEvent
    data class Message(val text: String) : AuthEvent
}

@HiltViewModel
class AuthViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(AuthUiState())
    val state = _state.asStateFlow()
    private val _events = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun setMode(register: Boolean) = _state.update {
        it.copy(isRegister = register, nameError = null, emailError = null, passwordError = null, confirmError = null, formError = null)
    }
    fun onName(v: String) = _state.update { it.copy(name = v, nameError = null) }
    fun onEmail(v: String) = _state.update { it.copy(email = v, emailError = null, formError = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, passwordError = null, formError = null) }
    fun onConfirm(v: String) = _state.update { it.copy(confirm = v, confirmError = null) }

    private fun emailProblem(email: String) = when {
        email.isBlank() -> "Please enter your email"
        !Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() -> "Please enter a valid email (e.g. name@domain.com)"
        else -> null
    }

    fun submit() {
        val s = _state.value
        if (s.loading) return
        val errors = if (s.isRegister) s.copy(
            nameError = if (s.name.isBlank()) "Please enter your name" else null,
            emailError = emailProblem(s.email),
            passwordError = if (s.password.length < 8) "Password must be at least 8 characters" else null,
            confirmError = if (s.confirm != s.password) "Passwords don't match" else null,
        ) else s.copy(
            emailError = emailProblem(s.email),
            passwordError = if (s.password.isEmpty()) "Please enter your password" else null,
        )
        if (listOf(errors.nameError, errors.emailError, errors.passwordError, errors.confirmError).any { it != null }) {
            _state.value = errors
            return
        }
        _state.update { it.copy(loading = true, formError = null) }
        viewModelScope.launch {
            val result = if (s.isRegister) auth.register(s.name, s.email, s.password) else auth.login(s.email, s.password)
            result
                .onSuccess { _events.emit(AuthEvent.Authenticated(it.families.isNotEmpty())) }
                .onFailure { e -> showError(e as? AppError ?: AppError(e.message ?: "")) }
            _state.update { it.copy(loading = false) }
        }
    }

    // Put server errors next to the field they belong to.
    private fun showError(e: AppError) = _state.update {
        when (e.code) {
            "EMAIL_IN_USE" -> it.copy(emailError = e.message)
            "INVALID_CREDENTIALS" -> it.copy(passwordError = e.message)
            "VALIDATION_ERROR" -> when (e.field) {
                "email" -> it.copy(emailError = e.message)
                "password" -> it.copy(passwordError = e.message)
                "displayName" -> it.copy(nameError = e.message)
                else -> it.copy(formError = e.message)
            }
            else -> it.copy(formError = e.message)
        }
    }

    fun openForgot() = _state.update { it.copy(showForgot = true, forgotEmail = it.email, forgotError = null) }
    fun closeForgot() = _state.update { it.copy(showForgot = false) }
    fun onForgotEmail(v: String) = _state.update { it.copy(forgotEmail = v, forgotError = null) }

    fun sendReset() {
        val email = _state.value.forgotEmail
        emailProblem(email)?.let { msg -> _state.update { it.copy(forgotError = msg) }; return }
        _state.update { it.copy(forgotLoading = true) }
        viewModelScope.launch {
            auth.forgotPassword(email)
                .onSuccess { msg ->
                    _state.update { it.copy(showForgot = false, forgotLoading = false) }
                    _events.emit(AuthEvent.Message(msg.ifBlank { "If an account exists for this email, we've sent reset instructions." }))
                }
                .onFailure { e -> _state.update { it.copy(forgotLoading = false, forgotError = e.message) } }
        }
    }
}

// ------------------------------------------------------------------ UI

@Composable
fun AuthScreen(
    startWithRegister: Boolean,
    onAuthenticated: (hasFamily: Boolean) -> Unit,
    vm: AuthViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val focus = LocalFocusManager.current

    LaunchedEffect(Unit) { if (startWithRegister) vm.setMode(true) }
    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is AuthEvent.Authenticated -> onAuthenticated(e.hasFamily)
                is AuthEvent.Message -> snackbar.showSnackbar(e.text)
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = Vault.Cream) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header
            Spacer(Modifier.height(if (state.isRegister) 4.dp else 20.dp))
            VaultLogo(size = if (state.isRegister) 64.dp else 80.dp)
            Spacer(Modifier.height(12.dp))
            Text("Family Vault", style = MaterialTheme.typography.headlineSmall)
            Text("Preserve your family's story", style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary)
            Spacer(Modifier.height(if (state.isRegister) 20.dp else 28.dp))

            val next = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) })
            val done = KeyboardActions(onDone = { focus.clearFocus(); vm.submit() })

            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (state.isRegister) {
                    VaultTextField(
                        value = state.name, onValueChange = vm::onName, label = "Full name",
                        placeholder = "e.g. Ahmed Khan", leadingIcon = Icons.Outlined.Person, error = state.nameError,
                        enabled = !state.loading,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                        keyboardActions = next,
                    )
                }
                VaultTextField(
                    value = state.email, onValueChange = vm::onEmail, label = "Email address",
                    placeholder = "Enter your email", leadingIcon = Icons.Outlined.Email, error = state.emailError,
                    enabled = !state.loading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    keyboardActions = next,
                )
                VaultTextField(
                    value = state.password, onValueChange = vm::onPassword,
                    label = if (state.isRegister) "Create password" else "Password",
                    placeholder = if (state.isRegister) "At least 8 characters" else "Enter your password",
                    leadingIcon = Icons.Outlined.Lock, isPassword = true, error = state.passwordError,
                    enabled = !state.loading,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (state.isRegister) ImeAction.Next else ImeAction.Done,
                    ),
                    keyboardActions = if (state.isRegister) next else done,
                )
                if (state.isRegister) {
                    val matches = state.confirm.isNotEmpty() && state.confirm == state.password
                    VaultTextField(
                        value = state.confirm, onValueChange = vm::onConfirm, label = "Confirm password",
                        placeholder = "Re-enter password", leadingIcon = Icons.Outlined.VerifiedUser,
                        isPassword = !matches, error = state.confirmError, enabled = !state.loading,
                        trailing = if (matches) { { Icon(Icons.Filled.CheckCircle, "Passwords match", tint = Vault.Teal) } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = done,
                    )
                    // Honest privacy promise (no end-to-end encryption claim).
                    InfoNote(
                        bold = "Private by default.",
                        text = "Only family members you invite can see your photos and stories.",
                        icon = Icons.Outlined.Lock,
                    )
                } else {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        TextButton(onClick = vm::openForgot, modifier = Modifier.height(48.dp)) {
                            Text(
                                "Forgot password?",
                                style = MaterialTheme.typography.labelMedium,
                                color = Vault.Teal,
                                textDecoration = TextDecoration.Underline,
                            )
                        }
                    }
                }

                state.formError?.let { InfoNote(it, tone = NoteTone.Error) }

                PrimaryButton(
                    text = if (state.isRegister) "Create Account" else "Log In",
                    loadingText = if (state.isRegister) "Creating your account…" else "Logging in…",
                    onClick = { focus.clearFocus(); vm.submit() },
                    loading = state.loading,
                    icon = if (state.isRegister) null else Icons.AutoMirrored.Filled.ArrowForward,
                )
            }

            Spacer(Modifier.height(24.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Vault.BorderLight))
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (state.isRegister) "Already have an account?" else "Don't have an account?",
                    style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary,
                )
                TextButton(onClick = { vm.setMode(!state.isRegister) }, enabled = !state.loading, modifier = Modifier.height(48.dp)) {
                    Text(
                        if (state.isRegister) "Log in" else "Create one",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Vault.Teal, textDecoration = TextDecoration.Underline,
                    )
                }
            }
        }
    }

    if (state.showForgot) {
        AlertDialog(
            onDismissRequest = vm::closeForgot,
            containerColor = Vault.Cream,
            title = { Text("Reset your password", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column {
                    Text("Enter your email and we'll send you a link to set a new password.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(16.dp))
                    VaultTextField(
                        value = state.forgotEmail, onValueChange = vm::onForgotEmail, label = "Email address",
                        leadingIcon = Icons.Outlined.Email, error = state.forgotError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.sendReset() }),
                    )
                }
            },
            confirmButton = {
                PrimaryButton("Send link", onClick = vm::sendReset, loading = state.forgotLoading, modifier = Modifier.padding(horizontal = 8.dp))
            },
            dismissButton = {
                TextButton(onClick = vm::closeForgot, modifier = Modifier.height(48.dp)) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium, color = Vault.InkSecondary)
                }
            },
        )
    }
}
