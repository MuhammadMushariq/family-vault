package com.example.familyvault.feature.people

import com.example.familyvault.feature.documents.CategoryIcon
import com.example.familyvault.data.DocumentCategory
import androidx.compose.material.icons.outlined.FolderShared
import com.example.familyvault.data.Visibility

import com.example.familyvault.feature.recipes.RecipePhoto
import com.example.familyvault.data.RecipeCategory
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.ChevronRight

import android.net.Uri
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Park
import com.example.familyvault.core.network.RelativeDto
import com.example.familyvault.data.Relation
import com.example.familyvault.data.StoryCategory
import com.example.familyvault.core.audio.formatLength
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.MemoryDto
import com.example.familyvault.core.network.AddedByDto
import com.example.familyvault.core.network.ProfileDetailDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.MemoryRepository
import com.example.familyvault.data.PersonInput
import com.example.familyvault.data.ProfileRepository
import com.example.familyvault.feature.family.PhotoCircle
import com.example.familyvault.feature.home.PhotoViewer
import com.example.familyvault.navigation.PersonEditRoute
import com.example.familyvault.navigation.PersonProfileRoute
import com.example.familyvault.ui.components.FieldTag
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.components.Pill
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.VaultTextField
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// =================================================================== Add / Edit person

data class PersonFormState(
    val isEdit: Boolean = false,
    val loadingExisting: Boolean = false,
    val loadError: String? = null,
    val existingPhotoUrl: String? = null,
    val newPhoto: Uri? = null,
    val fullName: String = "",
    val gender: String? = null,
    val birth: String = "",
    val deceased: Boolean = false,
    val death: String = "",
    val birthplace: String = "",
    val biography: String = "",
    val nameError: String? = null,
    val birthError: String? = null,
    val deathError: String? = null,
    val error: String? = null,
    val saving: Boolean = false,
)

@HiltViewModel
class PersonEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val profiles: ProfileRepository,
) : ViewModel() {
    private val profileId: String? = savedState.toRoute<PersonEditRoute>().profileId
    private val _state = MutableStateFlow(PersonFormState(isEdit = profileId != null, loadingExisting = profileId != null))
    val state = _state.asStateFlow()
    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saved = _saved.asSharedFlow()

    init { if (profileId != null) loadExisting(profileId) }

    private fun loadExisting(id: String) = viewModelScope.launch {
        _state.update { it.copy(loadingExisting = true, loadError = null) }
        profiles.get(id)
            .onSuccess { p ->
                _state.update {
                    it.copy(
                        loadingExisting = false,
                        existingPhotoUrl = if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null,
                        fullName = p.fullName,
                        gender = p.gender,
                        birth = PartialDate.toInput(p.birthDate),
                        deceased = p.isDeceased,
                        death = PartialDate.toInput(p.deathDate),
                        birthplace = p.birthplace.orEmpty(),
                        biography = p.biography.orEmpty(),
                    )
                }
            }
            .onFailure { e -> _state.update { it.copy(loadingExisting = false, loadError = e.message) } }
    }

    fun retryLoad() { profileId?.let(::loadExisting) }
    fun onPhoto(uri: Uri?) { if (uri != null) _state.update { it.copy(newPhoto = uri) } }
    fun onName(v: String) = _state.update { it.copy(fullName = v, nameError = null) }
    fun onGender(v: String) = _state.update { it.copy(gender = if (it.gender == v) null else v) } // tap again to clear
    fun onBirth(v: String) = _state.update { it.copy(birth = v, birthError = null) }
    fun onDeceased(v: Boolean) = _state.update { it.copy(deceased = v, deathError = null) }
    fun onDeath(v: String) = _state.update { it.copy(death = v, deathError = null) }
    fun onBirthplace(v: String) = _state.update { it.copy(birthplace = v) }
    fun onBiography(v: String) = _state.update { it.copy(biography = v) }

    fun save() {
        val s = _state.value
        if (s.saving) return
        val birth = PartialDate.parse(s.birth)
        val death = if (s.deceased) PartialDate.parse(s.death) else PartialDate.Parsed.Ok(null)
        var next = s.copy(
            nameError = if (s.fullName.isBlank()) "Please enter a full name" else null,
            birthError = (birth as? PartialDate.Parsed.Invalid)?.message,
            deathError = (death as? PartialDate.Parsed.Invalid)?.message,
        )
        val b = (birth as? PartialDate.Parsed.Ok)?.value
        val d = (death as? PartialDate.Parsed.Ok)?.value
        if (b != null && d != null && d < b) next = next.copy(deathError = "Date of passing can't be before date of birth")
        if (listOf(next.nameError, next.birthError, next.deathError).any { it != null }) {
            _state.value = next
            return
        }
        _state.value = next.copy(saving = true, error = null)
        val input = PersonInput(s.fullName, s.gender, b, s.deceased, d, s.birthplace, s.biography)
        viewModelScope.launch {
            val result = if (profileId == null) profiles.create(input, s.newPhoto) else profiles.update(profileId, input, s.newPhoto)
            result
                .onSuccess { _saved.emit(Unit) }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(saving = false) }
        }
    }
}

@Composable
fun PersonEditScreen(onDone: () -> Unit, vm: PersonEditViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPhoto(it) }
    LaunchedEffect(Unit) { vm.saved.collect { onDone() } }

    Scaffold(
        topBar = { VaultTopBar(if (s.isEdit) "Edit Family Member" else "Add Family Member", onBack = onDone, backEnabled = !s.saving) },
        bottomBar = {
            if (!s.loadingExisting && s.loadError == null) {
                Box(Modifier.background(Color.White).navigationBarsPadding().imePadding().padding(16.dp)) {
                    PrimaryButton(
                        if (s.isEdit) "Save Changes" else "Save Family Member",
                        onClick = vm::save, loading = s.saving, loadingText = "Saving…", icon = Icons.Filled.Check,
                    )
                }
            }
        },
        containerColor = Vault.Cream,
    ) { padding ->
        when {
            s.loadingExisting -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Vault.Teal)
            }
            s.loadError != null -> MessageState(
                "Couldn't load this person", s.loadError!!, icon = Icons.Outlined.CloudOff,
                actionText = "Try again", onAction = vm::retryLoad, modifier = Modifier.fillMaxSize().padding(padding),
            )
            else -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                PhotoCircle(
                    uri = s.newPhoto ?: s.existingPhotoUrl,
                    label = "Add photo",
                    caption = if (s.newPhoto != null || s.existingPhotoUrl != null) "Tap to change photo" else "Portrait or heirloom photo (optional)",
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !s.saving,
                )
                if (!s.isEdit) {
                    InfoNote(
                        bold = "Only the full name is required.",
                        text = "Everything else can be added now or later, by anyone in the family.",
                        tone = NoteTone.Warning,
                    )
                }
                VaultTextField(
                    value = s.fullName, onValueChange = vm::onName, label = "Full name", tag = FieldTag.Required,
                    placeholder = "e.g. Haroon Rashid Khan", error = s.nameError, enabled = !s.saving,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                )
                Column {
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                        Text("Gender", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        Text("Optional", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal), color = Vault.InkMuted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("MALE" to "Male", "FEMALE" to "Female", "UNSPECIFIED" to "Prefer not to say").forEach { (value, label) ->
                            val selected = s.gender == value
                            FilterChip(
                                selected = selected,
                                onClick = { vm.onGender(value) },
                                enabled = !s.saving,
                                label = {
                                    Text(
                                        label,
                                        style = if (label.length > 8) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                                        textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth(),
                                    )
                                },
                                leadingIcon = if (selected) { { Icon(Icons.Filled.Check, null, modifier = Modifier.size(18.dp)) } } else null,
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color.White, selectedContainerColor = Vault.Teal,
                                    selectedLabelColor = Color.White, selectedLeadingIconColor = Color.White,
                                ),
                                modifier = Modifier.weight(1f).height(56.dp),
                            )
                        }
                    }
                }
                VaultTextField(
                    value = s.birth, onValueChange = vm::onBirth, label = "Date of birth", tag = FieldTag.Optional,
                    placeholder = "e.g. 1942 or 14/08/1942", error = s.birthError, enabled = !s.saving,
                    helper = "Only know the year? That's fine.",
                    trailing = { Icon(Icons.Outlined.CalendarMonth, null, tint = Vault.InkMuted) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                Surface(shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("This person has passed away", style = MaterialTheme.typography.labelMedium)
                                Text("Shows \"In memory\" on their profile", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                            }
                            Switch(
                                checked = s.deceased, onCheckedChange = vm::onDeceased, enabled = !s.saving,
                                colors = SwitchDefaults.colors(checkedTrackColor = Vault.Teal),
                            )
                        }
                        if (s.deceased) {
                            Spacer(Modifier.height(14.dp))
                            VaultTextField(
                                value = s.death, onValueChange = vm::onDeath, label = "Date of passing", tag = FieldTag.Optional,
                                placeholder = "e.g. 2018 or 22/10/2018", error = s.deathError, enabled = !s.saving,
                            )
                        }
                    }
                }
                VaultTextField(
                    value = s.birthplace, onValueChange = vm::onBirthplace, label = "Birthplace", tag = FieldTag.Optional,
                    placeholder = "City, province or country", enabled = !s.saving,
                    trailing = { Icon(Icons.Outlined.LocationOn, null, tint = Vault.InkMuted) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                VaultTextField(
                    value = s.biography, onValueChange = vm::onBiography, label = "Short biography", tag = FieldTag.Optional,
                    placeholder = "Memories, work, favourite sayings, important moments…",
                    singleLine = false, minLines = 4, enabled = !s.saving,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                s.error?.let { InfoNote(it, tone = NoteTone.Error) }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

// =================================================================== Person profile

sealed interface ProfileState {
    data object Loading : ProfileState
    data class Ready(val profile: ProfileDetailDto) : ProfileState
    data class Error(val message: String) : ProfileState
}

@HiltViewModel
class PersonProfileViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val profiles: ProfileRepository,
    memories: MemoryRepository,
) : ViewModel() {
    val profileId: String = savedState.toRoute<PersonProfileRoute>().profileId
    private val _state = MutableStateFlow<ProfileState>(ProfileState.Loading)
    val state = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { merge(profiles.changes, memories.changes).collect { load(quiet = true) } }
    }

    fun load(quiet: Boolean = false) = viewModelScope.launch {
        if (!quiet) _state.value = ProfileState.Loading
        profiles.get(profileId)
            .onSuccess { _state.value = ProfileState.Ready(it) }
            .onFailure { e -> if (!quiet || _state.value !is ProfileState.Ready) _state.value = ProfileState.Error(e.message ?: "") }
    }

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()

    /** Removes only the connection; both people stay in the family. */
    fun removeLink(relationshipId: String) = viewModelScope.launch {
        profiles.removeLink(relationshipId)
            .onSuccess { _messages.emit("Connection removed") }
            .onFailure { e -> _messages.emit(e.message ?: "Couldn't remove the connection.") }
    }
}

@Composable
fun PersonProfileScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenMemory: (String) -> Unit,
    onAddRelative: (profileId: String, relation: Relation) -> Unit,
    onOpenStory: (String) -> Unit,
    onRecordWith: (String) -> Unit,
    onOpenRecipe: (String) -> Unit,
    onAddRecipeFor: (String) -> Unit,
    onOpenDocument: (String) -> Unit,
    onAddDocumentFor: (String) -> Unit,
    vm: PersonProfileViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var removing by remember { mutableStateOf<Pair<RelativeDto, String>?>(null) } // relative + how they're related
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = {
            VaultTopBar("Profile", onBack = onBack) {
                // Everyone in the family can edit people in the tree (agreed rule).
                if (state is ProfileState.Ready) {
                    IconButton(
                        onClick = { onEdit(vm.profileId) },
                        modifier = Modifier.padding(end = 8.dp).size(48.dp).clip(CircleShape).background(Color.White).border(1.dp, Vault.Border, CircleShape),
                    ) { Icon(Icons.Outlined.Edit, contentDescription = "Edit profile", tint = Vault.Teal) }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = Vault.Cream,
    ) { padding ->
        when (val s = state) {
            ProfileState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Vault.Teal)
            }
            is ProfileState.Error -> MessageState(
                "Couldn't load this person", s.message, icon = Icons.Outlined.CloudOff,
                actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize().padding(padding),
            )
            is ProfileState.Ready -> ProfileContent(
                p = s.profile,
                modifier = Modifier.padding(padding),
                onOpenPhoto = { m -> onOpenMemory(m.id) },
                onOpenPerson = onOpenPerson,
                onAddRelative = { relation -> onAddRelative(s.profile.id, relation) },
                onRemoveLink = { relative, how -> removing = relative to how },
                onOpenStory = onOpenStory,
                onRecordWith = { onRecordWith(s.profile.id) },
                onOpenRecipe = onOpenRecipe,
                onAddRecipe = { onAddRecipeFor(s.profile.id) },
                onOpenDocument = onOpenDocument,
                onAddDocument = { onAddDocumentFor(s.profile.id) },
            )
        }
    }

    removing?.let { (relative, how) ->
        val p = (state as? ProfileState.Ready)?.profile
        AlertDialog(
            onDismissRequest = { removing = null },
            containerColor = Vault.Cream,
            title = { Text("Remove this connection?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "${relative.fullName} will no longer be shown as ${p?.fullName ?: "this person"}'s $how. " +
                        "Both people stay in the family — only the link between them is removed.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = { relative.relationshipId?.let(vm::removeLink); removing = null }, modifier = Modifier.height(48.dp)) {
                    Text("Remove", style = MaterialTheme.typography.labelLarge, color = Vault.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }, modifier = Modifier.height(48.dp)) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = Vault.Teal)
                }
            },
        )
    }
}

@Composable
private fun ProfileContent(
    p: ProfileDetailDto,
    modifier: Modifier,
    onOpenPhoto: (com.example.familyvault.core.network.TaggedMemoryDto) -> Unit,
    onOpenPerson: (String) -> Unit,
    onAddRelative: (Relation) -> Unit,
    onRemoveLink: (RelativeDto, String) -> Unit,
    onOpenStory: (String) -> Unit,
    onRecordWith: () -> Unit,
    onOpenRecipe: (String) -> Unit,
    onAddRecipe: () -> Unit,
    onOpenDocument: (String) -> Unit,
    onAddDocument: () -> Unit,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Header
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Box(
                    Modifier.size(124.dp).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFFE7D6C2), Color(0xFFBFA78D)))).padding(4.dp),
                ) {
                    PersonAvatar(p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null, size = 116.dp, ring = Color.White)
                }
                if (p.isDeceased) Pill("In memory", modifier = Modifier.align(Alignment.BottomEnd))
            }
            Spacer(Modifier.height(12.dp))
            Text(p.fullName, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            if (p.isYou) Pill("This is you", bg = Vault.Terracotta, fg = Color.White, border = null, modifier = Modifier.padding(vertical = 4.dp))
            PartialDate.lifeSpan(p.birthDate, p.deathDate, p.isDeceased)?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = Vault.InkSecondary)
            }
            val fullDates = listOfNotNull(
                PartialDate.display(p.birthDate)?.takeIf { p.birthDate!!.length > 4 }?.let { "Born $it" },
                PartialDate.display(p.deathDate)?.takeIf { p.deathDate!!.length > 4 }?.let { "Passed $it" },
            )
            if (fullDates.isNotEmpty()) {
                Text(fullDates.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted)
            }
            p.birthplace?.let {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Vault.Parchment).border(1.dp, Vault.Border, RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.LocationOn, null, tint = Vault.Teal, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Born in $it", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                }
            }
        }

        // About
        Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AutoStories, null, tint = Vault.Teal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ABOUT & LIFE STORY", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    p.biography ?: "No life story yet. Tap the pencil above to add what you know.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (p.biography != null) Vault.Ink else Vault.InkMuted,
                )
            }
        }

        FamilySection(p, onOpenPerson, onAddRelative, onRemoveLink)

        // Photos they're tagged in (only the ones this user is allowed to see)
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Photos", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(8.dp))
                Text(
                    "${p.taggedMemories.size}", style = MaterialTheme.typography.labelSmall, color = Vault.Teal,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Vault.TealSoft).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            if (p.taggedMemories.isEmpty()) {
                Text(
                    "No photos of ${p.fullName.split(" ").first()} yet. Tag them when you add a photo.",
                    style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted,
                )
            } else {
                // A simple 3-column grid; profiles rarely have hundreds of tagged photos.
                p.taggedMemories.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            Surface(
                                onClick = { onOpenPhoto(m) },
                                shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Vault.Border),
                                modifier = Modifier.weight(1f).aspectRatio(1f),
                            ) {
                                Box {
                                    SubcomposeAsyncImage(
                                        model = ApiUrls.memoryImage(m.id), contentDescription = m.title,
                                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                                        loading = { Box(Modifier.fillMaxSize().background(Vault.Parchment)) },
                                    )
                                    PartialDate.year(m.takenDate)?.let { y ->
                                        Text(
                                            "$y", style = MaterialTheme.typography.labelSmall, color = Color.White,
                                            modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).clip(RoundedCornerShape(4.dp))
                                                .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // Voice stories where this person is the speaker (only the ones you may listen to)
        Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Mic, null, tint = Vault.Teal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("VOICE STORIES", style = MaterialTheme.typography.labelSmall, color = Vault.Teal, modifier = Modifier.weight(1f))
                    if (p.voiceStories.isNotEmpty()) Text("${p.voiceStories.size}", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                }
                if (p.voiceStories.isEmpty()) {
                    Text(
                        "No recordings of ${p.fullName.split(" ").first()} yet.",
                        style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted, modifier = Modifier.padding(top = 8.dp),
                    )
                }
                p.voiceStories.forEach { st ->
                    Spacer(Modifier.height(8.dp))
                    Surface(onClick = { onOpenStory(st.id) }, shape = RoundedCornerShape(14.dp), color = Vault.Cream, border = BorderStroke(1.dp, Vault.Border)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(Vault.Teal), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = Color.White)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(st.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(StoryCategory.from(st.category)?.label, formatLength(st.durationSec)).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onRecordWith,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Vault.TealSoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Vault.TealSoft, contentColor = Vault.Teal),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Outlined.Mic, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Record a story with ${p.fullName.split(" ").first()}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Recipes that are this person's (only the ones you may see)
        Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Outlined.MenuBook, null, tint = Vault.Teal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("RECIPES", style = MaterialTheme.typography.labelSmall, color = Vault.Teal, modifier = Modifier.weight(1f))
                    if (p.recipes.isNotEmpty()) Text("${p.recipes.size}", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                }
                if (p.recipes.isEmpty()) {
                    Text(
                        "No recipes from ${p.fullName.split(" ").first()} yet.",
                        style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted, modifier = Modifier.padding(top = 8.dp),
                    )
                }
                p.recipes.forEach { rc ->
                    Spacer(Modifier.height(8.dp))
                    Surface(onClick = { onOpenRecipe(rc.id) }, shape = RoundedCornerShape(14.dp), color = Vault.Cream, border = BorderStroke(1.dp, Vault.Border)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            RecipePhoto(rc.id, rc.hasPhoto, rc.updatedAt, null, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(rc.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                RecipeCategory.from(rc.category)?.let { Text(it.label, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary) }
                            }
                            Icon(Icons.Filled.ChevronRight, null, tint = Vault.InkMuted)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onAddRecipe,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Vault.TealSoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Vault.TealSoft, contentColor = Vault.Teal),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add ${p.fullName.split(" ").first()}'s recipe", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Documents about this person (only the ones you may see)
        Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.FolderShared, null, tint = Vault.Teal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("DOCUMENTS", style = MaterialTheme.typography.labelSmall, color = Vault.Teal, modifier = Modifier.weight(1f))
                    if (p.documents.isNotEmpty()) Text("${p.documents.size}", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                }
                if (p.documents.isEmpty()) {
                    Text(
                        "No documents about ${p.fullName.split(" ").first()} that you can see.",
                        style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted, modifier = Modifier.padding(top = 8.dp),
                    )
                }
                p.documents.forEach { dc ->
                    Spacer(Modifier.height(8.dp))
                    Surface(onClick = { onOpenDocument(dc.id) }, shape = RoundedCornerShape(14.dp), color = Vault.Cream, border = BorderStroke(1.dp, Vault.Border)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            CategoryIcon(DocumentCategory.from(dc.category), 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(dc.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(DocumentCategory.from(dc.category).label, Visibility.fromApi(dc.visibility).label).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
                                )
                            }
                            Icon(Icons.Filled.ChevronRight, null, tint = Vault.InkMuted)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onAddDocument,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Vault.TealSoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Vault.TealSoft, contentColor = Vault.Teal),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add a document about ${p.fullName.split(" ").first()}", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        val credit = listOfNotNull(
            p.addedBy?.let { "Added by $it" },
            p.lastEditedBy?.takeIf { it != p.addedBy }?.let { "last edited by $it" },
        ).joinToString(" · ")
        if (credit.isNotEmpty()) {
            Text(credit, style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(8.dp))
    }
}


// =================================================================== Family section (Phase 2)

@Composable
private fun FamilySection(
    p: ProfileDetailDto,
    onOpenPerson: (String) -> Unit,
    onAddRelative: (Relation) -> Unit,
    onRemoveLink: (RelativeDto, String) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    val f = p.family
    val hasAny = f.parents.isNotEmpty() || f.spouses.isNotEmpty() || f.children.isNotEmpty() || f.siblings.isNotEmpty()

    Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Park, null, tint = Vault.Teal, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("FAMILY", style = MaterialTheme.typography.labelSmall, color = Vault.Teal, modifier = Modifier.weight(1f))
                if (hasAny) {
                    TextButton(onClick = { editing = !editing }, modifier = Modifier.height(40.dp)) {
                        Text(if (editing) "Done" else "Edit links", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                    }
                }
            }
            if (!hasAny) {
                Text(
                    "No relatives connected yet. Add a parent, child or husband/wife to place ${p.fullName.split(" ").first()} in the tree.",
                    style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted, modifier = Modifier.padding(top = 8.dp),
                )
            }
            RelativeGroup("Parents", "parent", f.parents, editing, onOpenPerson, onRemoveLink)
            RelativeGroup(if (f.spouses.size == 1) "Husband / Wife" else "Husbands / Wives", "husband or wife", f.spouses, editing, onOpenPerson, onRemoveLink)
            RelativeGroup("Children", "child", f.children, editing, onOpenPerson, onRemoveLink)
            RelativeGroup("Brothers & sisters", "brother or sister", f.siblings, editing, onOpenPerson, onRemoveLink)
            if (editing && f.siblings.isNotEmpty()) {
                Text(
                    "Brothers and sisters are connected through their parents. To change them, edit the parents' links.",
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, modifier = Modifier.padding(top = 6.dp),
                )
            }

            Spacer(Modifier.height(12.dp))
            Box {
                OutlinedButton(
                    onClick = { addMenu = true },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Vault.TealSoftBorder),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Vault.TealSoft, contentColor = Vault.Teal),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add a relative", style = MaterialTheme.typography.labelMedium)
                }
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }, containerColor = Color.White) {
                    val first = p.fullName.split(" ").first()
                    listOf(
                        Triple(Relation.PARENT, "Parent", f.parents.size < 2),
                        Triple(Relation.SPOUSE, "Husband or wife", true),
                        Triple(Relation.CHILD, "Child", true),
                        Triple(Relation.SIBLING, "Brother or sister", f.parents.isNotEmpty()),
                    ).forEach { (relation, label, enabled) ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(label, style = MaterialTheme.typography.bodyMedium)
                                    if (!enabled) Text(
                                        if (relation == Relation.PARENT) "$first already has two parents" else "Add a parent first",
                                        style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted,
                                    )
                                }
                            },
                            enabled = enabled,
                            onClick = { addMenu = false; onAddRelative(relation) },
                            modifier = Modifier.heightIn(min = 52.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RelativeGroup(
    title: String,
    how: String,
    people: List<RelativeDto>,
    editing: Boolean,
    onOpenPerson: (String) -> Unit,
    onRemoveLink: (RelativeDto, String) -> Unit,
) {
    if (people.isEmpty()) return
    Spacer(Modifier.height(12.dp))
    Text(title, style = MaterialTheme.typography.labelMedium, color = Vault.InkSecondary)
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        people.forEach { r ->
            Surface(
                onClick = { onOpenPerson(r.id) },
                shape = RoundedCornerShape(50),
                color = Vault.Cream,
                border = BorderStroke(1.dp, Vault.Border),
            ) {
                Row(Modifier.heightIn(min = 48.dp).padding(start = 4.dp, end = if (editing && r.relationshipId != null) 0.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    PersonAvatar(r.fullName, if (r.hasPhoto) ApiUrls.profilePhoto(r.id, r.updatedAt) else null, size = 38.dp)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            r.fullName + if (r.isYou) " (you)" else "",
                            style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        PartialDate.lifeSpan(r.birthDate, r.deathDate, r.isDeceased)?.replace(Regex(" \\(Age \\d+\\)"), "")?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize), color = Vault.InkMuted)
                        }
                    }
                    if (editing && r.relationshipId != null) {
                        IconButton(onClick = { onRemoveLink(r, how) }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove link to ${r.fullName}", tint = Vault.Error, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}
