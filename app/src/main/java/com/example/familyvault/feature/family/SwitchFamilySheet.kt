package com.example.familyvault.feature.family

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.FamilyDto
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.SecondaryButton
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SwitchFamilyState(val families: List<FamilyDto> = emptyList(), val currentId: String? = null, val loading: Boolean = true, val error: String? = null)

@HiltViewModel
class SwitchFamilyViewModel @Inject constructor(private val repo: FamilyRepository) : ViewModel() {
    private val _state = MutableStateFlow(SwitchFamilyState(currentId = repo.currentFamilyId))
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repo.list()
                .onSuccess { list -> _state.update { it.copy(families = list, loading = false) } }
                .onFailure { e -> _state.update { it.copy(error = e.message, loading = false) } }
        }
    }

    fun choose(id: String) = repo.switchTo(id)
}

/** "Your families": open another family, start a new one, or join one with a code. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwitchFamilySheet(
    onDismiss: () -> Unit,
    onSwitched: () -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    vm: SwitchFamilyViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Vault.Cream) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Your families", style = MaterialTheme.typography.headlineSmall)
            Text("You can belong to more than one family — for example your own and your in-laws'.", style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary)
            when {
                s.loading -> Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
                s.error != null -> InfoNote(s.error!!, tone = NoteTone.Error)
                else -> s.families.forEach { f ->
                    val current = f.id == s.currentId
                    Surface(
                        onClick = { if (current) onDismiss() else { vm.choose(f.id); onSwitched() } },
                        shape = RoundedCornerShape(18.dp), color = Color.White,
                        border = BorderStroke(if (current) 2.dp else 1.dp, if (current) Vault.Teal else Vault.Border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.heightIn(min = 80.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Vault.Parchment), contentAlignment = Alignment.Center) {
                                if (f.hasCover) AsyncImage(ApiUrls.familyCover(f.id, f.updatedAt), null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp))
                                else Icon(Icons.Outlined.Park, null, tint = Vault.Teal)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull("${f.memberCount} ${if (f.memberCount == 1) "member" else "members"}", f.origin).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(if (current) "Open now" else "Tap to open", style = MaterialTheme.typography.labelSmall, color = if (current) Vault.Teal else Vault.InkMuted)
                            }
                            if (current) Box(Modifier.size(32.dp).clip(CircleShape).background(Vault.Teal), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                            else Box(Modifier.size(32.dp).border(2.dp, Vault.Border, CircleShape))
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            PrimaryButton("Start a new family", onClick = onCreate, icon = Icons.Filled.Add)
            SecondaryButton("Join with an invite code", onClick = onJoin, icon = Icons.Outlined.Key)
        }
    }
}
