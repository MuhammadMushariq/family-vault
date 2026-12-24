package com.example.familyvault.feature.family

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.FamilyDto
import com.example.familyvault.data.ActivityRepository
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.data.formatBytes
import com.example.familyvault.feature.stories.ConfirmDialog
import com.example.familyvault.ui.components.FieldTag
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.VaultTextField
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FamilySettingsState(
    val family: FamilyDto? = null,
    val loading: Boolean = true,
    val loadError: String? = null,
    val name: String = "",
    val description: String = "",
    val origin: String = "",
    val nameError: String? = null,
    val saving: Boolean = false,
    val coverBusy: Boolean = false,
    val dirty: Boolean = false,
    val exporting: Boolean = false,
    val exportBytes: Long = 0,
    val leaving: Boolean = false,
    val deleting: Boolean = false,
    val deleteError: String? = null,
)

@HiltViewModel
class FamilySettingsViewModel @Inject constructor(
    private val families: FamilyRepository,
    private val activity: ActivityRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(FamilySettingsState())
    val state = _state.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()
    /** Emits the family to open next after leaving or deleting (null: you have no family left). */
    private val _left = MutableSharedFlow<String?>(extraBufferCapacity = 1)
    val left = _left.asSharedFlow()
    private var exportJob: Job? = null

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true, loadError = null) }
        families.current()
            .onSuccess { f -> _state.update { it.copy(family = f, name = f.name, description = f.description.orEmpty(), origin = f.origin.orEmpty(), loading = false, dirty = false) } }
            .onFailure { e -> _state.update { it.copy(loading = false, loadError = e.message) } }
    }

    fun onName(v: String) = _state.update { it.copy(name = v, nameError = null, dirty = true) }
    fun onDescription(v: String) = _state.update { it.copy(description = v, dirty = true) }
    fun onOrigin(v: String) = _state.update { it.copy(origin = v, dirty = true) }

    fun save() {
        val s = _state.value
        if (s.name.isBlank()) { _state.update { it.copy(nameError = "Please enter the family's name") }; return }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            families.update(s.name, s.description, s.origin)
                .onSuccess { f -> _state.update { it.copy(family = f, dirty = false) }; _messages.emit("Saved") }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't save.") }
            _state.update { it.copy(saving = false) }
        }
    }

    fun setCover(uri: android.net.Uri?) {
        if (uri == null) return
        _state.update { it.copy(coverBusy = true) }
        viewModelScope.launch {
            families.setCover(uri)
                .onSuccess { f -> _state.update { it.copy(family = f) } }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't change the cover photo.") }
            _state.update { it.copy(coverBusy = false) }
        }
    }

    fun removeCover() {
        _state.update { it.copy(coverBusy = true) }
        viewModelScope.launch {
            families.removeCover()
                .onSuccess { f -> _state.update { it.copy(family = f) } }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't remove the cover photo.") }
            _state.update { it.copy(coverBusy = false) }
        }
    }

    fun downloadCopy() {
        val name = _state.value.family?.name ?: return
        _state.update { it.copy(exporting = true, exportBytes = 0) }
        exportJob = viewModelScope.launch {
            activity.downloadCopy(name) { b -> _state.update { it.copy(exportBytes = b) } }
                .onSuccess { file -> _messages.emit("Saved “$file” to Downloads › Family Vault") }
                .onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) _messages.emit(e.message ?: "The download didn't finish. Please try again.") }
            _state.update { it.copy(exporting = false) }
        }
    }

    fun cancelDownload() {
        exportJob?.cancel()
        _state.update { it.copy(exporting = false) }
    }

    fun leave() {
        _state.update { it.copy(leaving = true) }
        viewModelScope.launch {
            families.leave()
                .onSuccess { next -> _left.emit(next) }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't leave the family.") }
            _state.update { it.copy(leaving = false) }
        }
    }

    fun delete(confirmName: String) {
        _state.update { it.copy(deleting = true, deleteError = null) }
        viewModelScope.launch {
            families.delete(confirmName)
                .onSuccess { next -> _left.emit(next) }
                .onFailure { e -> _state.update { it.copy(deleteError = e.message) } }
            _state.update { it.copy(deleting = false) }
        }
    }

    fun clearDeleteError() = _state.update { it.copy(deleteError = null) }
}

@Composable
fun FamilySettingsScreen(onBack: () -> Unit, onLeftFamily: (String?) -> Unit, vm: FamilySettingsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmLeave by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.setCover(it) }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { vm.left.collect(onLeftFamily) }

    val tryBack: () -> Unit = { if (s.dirty) confirmDiscard = true else onBack() }
    BackHandler { tryBack() }

    Scaffold(
        topBar = { VaultTopBar("Family settings", onBack = tryBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (s.dirty) {
                Box(Modifier.background(Color.White).navigationBarsPadding().imePadding().padding(16.dp)) {
                    PrimaryButton("Save Changes", onClick = vm::save, loading = s.saving, loadingText = "Saving…", icon = Icons.Filled.Check)
                }
            }
        },
        containerColor = Vault.Cream,
    ) { padding ->
        val f = s.family
        when {
            s.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            f == null -> MessageState("Couldn't load the family", s.loadError ?: "Please try again.", icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize().padding(padding))
            else -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // ---- Cover photo
                Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp)).background(Vault.Parchment).border(1.dp, Vault.Border, RoundedCornerShape(20.dp))) {
                    if (f.hasCover) {
                        AsyncImage(model = ApiUrls.familyCover(f.id, f.updatedAt), contentDescription = "Family cover photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(Icons.Outlined.Park, null, tint = Vault.Teal, modifier = Modifier.size(36.dp))
                            Text("No cover photo yet", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted)
                        }
                    }
                    if (s.coverBusy) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
                    Row(Modifier.align(Alignment.BottomEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (f.hasCover) CoverButton("Remove", enabled = !s.coverBusy, onClick = vm::removeCover)
                        CoverButton(if (f.hasCover) "Change cover" else "Add cover", enabled = !s.coverBusy, icon = true) {
                            pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    }
                }

                // ---- Details
                VaultTextField(
                    value = s.name, onValueChange = vm::onName, label = "Family name", tag = FieldTag.Required, error = s.nameError, enabled = !s.saving,
                    placeholder = "e.g. The Khan Family", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                VaultTextField(
                    value = s.description, onValueChange = vm::onDescription, label = "About the family", tag = FieldTag.Optional, enabled = !s.saving,
                    placeholder = "A line or two, e.g. “Keeping Nana's stories alive”", singleLine = false, minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                VaultTextField(
                    value = s.origin, onValueChange = vm::onOrigin, label = "Where the family is from", tag = FieldTag.Optional, enabled = !s.saving,
                    placeholder = "e.g. Lahore, Pakistan", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                Text(
                    "Anyone in the family can change these details.",
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted,
                )

                // ---- Download a copy
                SectionLabel("Your copy")
                Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Outlined.Download, null, tint = Vault.Teal)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Download a copy (.zip)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Photos, voice stories, recipes, documents and the family tree — everything you can see. Saved to Downloads › Family Vault.",
                                    style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
                                )
                            }
                        }
                        if (s.exporting) {
                            Text("Downloading… ${formatBytes(s.exportBytes)}", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                            LinearProgressIndicator(color = Vault.Teal, trackColor = Vault.Parchment, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)))
                            TextButton(onClick = vm::cancelDownload, modifier = Modifier.height(48.dp)) { Text("Cancel", style = MaterialTheme.typography.labelLarge, color = Vault.InkSecondary) }
                        } else {
                            PrimaryButton("Download", onClick = vm::downloadCopy, icon = Icons.Outlined.Download)
                            Text("Large families can take a few minutes. Stay on this screen until it finishes.", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted)
                        }
                    }
                }

                // ---- Leaving and deleting
                SectionLabel("Leave or delete", color = Vault.Error)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFF8F7)).border(1.dp, Color(0xFFF6D2CC), RoundedCornerShape(18.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DangerRow(
                        icon = Icons.AutoMirrored.Outlined.Logout,
                        title = "Leave ${f.name}",
                        text = "You won't be able to open this family any more. What you added stays in the family.",
                        button = if (s.leaving) "Leaving…" else "Leave", filled = false, enabled = !s.leaving,
                    ) { confirmLeave = true }
                    if (f.isCreator) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFFCD9D4)))
                        DangerRow(
                            icon = Icons.Outlined.DeleteForever,
                            title = "Delete this family",
                            text = "Removes the whole family archive for all ${f.memberCount} ${if (f.memberCount == 1) "member" else "members"}. Only you can do this, because you started the family.",
                            button = "Delete", filled = true, enabled = !s.deleting,
                        ) { showDelete = true }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (confirmLeave) {
        val f = s.family
        ConfirmDialog(
            title = "Leave ${f?.name}?",
            text = buildString {
                append("You'll lose access to its photos, stories, recipes and documents. You can join again later with an invite code.")
                if (f?.isCreator == true) append("\n\nYou started this family, so the person who has been a member the longest will take over removing members and deleting the family.")
            },
            confirm = "Leave",
            onConfirm = { confirmLeave = false; vm.leave() },
            onDismiss = { confirmLeave = false },
        )
    }
    if (showDelete) {
        DeleteFamilyDialog(
            familyName = s.family?.name.orEmpty(),
            busy = s.deleting,
            error = s.deleteError,
            onConfirm = vm::delete,
            onDismiss = { showDelete = false; vm.clearDeleteError() },
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard your changes?",
            text = "The family details you changed haven't been saved.",
            confirm = "Discard",
            onConfirm = { confirmDiscard = false; onBack() },
            onDismiss = { confirmDiscard = false },
        )
    }
}

/** Deleting needs the family's name typed in, so it can't happen by accident. */
@Composable
private fun DeleteFamilyDialog(familyName: String, busy: Boolean, error: String?, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    val matches = typed.trim().equals(familyName.trim(), ignoreCase = true)
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Color.White,
        icon = { Icon(Icons.Outlined.DeleteForever, null, tint = Vault.Error, modifier = Modifier.size(32.dp)) },
        title = { Text("Delete $familyName?", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Everyone loses access to all photos, voice stories, recipes, documents and the family tree. This can't be undone.\n\nTip: use “Download a copy” first.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                VaultTextField(value = typed, onValueChange = { typed = it }, label = "Type the family name to confirm", placeholder = familyName, enabled = !busy)
                error?.let { InfoNote(it, tone = NoteTone.Error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(typed) }, enabled = matches && !busy, modifier = Modifier.height(48.dp)) {
                Text(if (busy) "Deleting…" else "Delete forever", style = MaterialTheme.typography.labelLarge, color = if (matches) Vault.Error else Vault.InkMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.height(48.dp)) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge, color = Vault.InkSecondary)
            }
        },
    )
}

@Composable
private fun CoverButton(text: String, enabled: Boolean, icon: Boolean = false, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.92f)) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon) { Icon(Icons.Outlined.PhotoCamera, null, tint = Vault.Teal, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
            Text(text, style = MaterialTheme.typography.labelMedium, color = Vault.TealDark)
        }
    }
}

@Composable
private fun SectionLabel(text: String, color: Color = Vault.InkMuted) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun DangerRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    text: String,
    button: String,
    filled: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(icon, null, tint = Color(0xFF991B1B))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Color(0xFF7F1D1D))
                Text(text, style = MaterialTheme.typography.bodySmall, color = Color(0xFF991B1B).copy(alpha = 0.8f))
            }
        }
        Surface(
            onClick = onClick, enabled = enabled, shape = RoundedCornerShape(14.dp),
            color = if (filled) Color(0xFFB91C1C) else Color.White,
            border = if (filled) null else BorderStroke(1.dp, Color(0xFFFCA5A5)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
                Text(button, style = MaterialTheme.typography.labelLarge, color = if (filled) Color.White else Color(0xFF991B1B))
            }
        }
    }
}
