package com.example.familyvault.feature.splash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familyvault.data.AuthRepository
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.VaultLogo
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SplashState {
    data object Loading : SplashState
    data object LoggedOut : SplashState
    data class Ready(val hasFamily: Boolean) : SplashState
    data class Error(val message: String) : SplashState
}

@HiltViewModel
class SplashViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow<SplashState>(SplashState.Loading)
    val state: StateFlow<SplashState> = _state.asStateFlow()

    init { check() }

    fun check() {
        _state.value = SplashState.Loading
        viewModelScope.launch {
            delay(600) // let the brand breathe for a moment
            if (!auth.isLoggedIn) {
                _state.value = SplashState.LoggedOut
                return@launch
            }
            auth.me()
                .onSuccess { _state.value = SplashState.Ready(it.families.isNotEmpty()) }
                .onFailure { e ->
                    _state.value = if (!auth.isLoggedIn) SplashState.LoggedOut else SplashState.Error(e.message ?: "")
                }
        }
    }

    fun logout() = viewModelScope.launch {
        auth.logout()
        _state.value = SplashState.LoggedOut
    }
}

@Composable
fun SplashScreen(
    onLoggedOut: () -> Unit,
    onReady: (hasFamily: Boolean) -> Unit,
    vm: SplashViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) {
        when (val s = state) {
            SplashState.LoggedOut -> onLoggedOut()
            is SplashState.Ready -> onReady(s.hasFamily)
            else -> Unit
        }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        VaultLogo(size = 104.dp)
        Spacer(Modifier.height(20.dp))
        Text("Family Vault", style = MaterialTheme.typography.displaySmall, color = Vault.Ink)
        Spacer(Modifier.height(6.dp))
        Text("Preserve your family's story", style = MaterialTheme.typography.bodyLarge, color = Vault.InkSecondary)
        Spacer(Modifier.height(40.dp))
        when (val s = state) {
            is SplashState.Error -> {
                Text(s.message, style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                PrimaryButton("Try again", onClick = vm::check)
                TextButton(onClick = { vm.logout() }, modifier = Modifier.height(48.dp)) {
                    Text("Log out", style = MaterialTheme.typography.labelMedium, color = Vault.InkSecondary)
                }
            }
            else -> CircularProgressIndicator(color = Vault.Teal, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
        }
    }
}
