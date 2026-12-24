package com.example.familyvault.feature.memory

import android.net.Uri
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.MemberDto
import com.example.familyvault.core.network.ProfileDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.data.MemoryEdit
import com.example.familyvault.data.MemoryRepository
import com.example.familyvault.data.NewMemory
import com.example.familyvault.data.ProfileRepository
import com.example.familyvault.data.Visibility
import com.example.familyvault.ui.components.FieldTag
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PersonAvatar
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
import androidx.navigation.toRoute
import com.example.familyvault.navigation.UploadMemoryRoute

// ------------------------------------------------------------------ State

data class UploadState(
    val isEdit: Boolean = false,
    val loadingExisting: Boolean = false,
    val loadError: String? = null,
    val existingPhotoUrl: String? = null,
    val photo: Uri? = null,
    val title: String = "",
    val date: String = "",
    val description: String = "",
    val tagged: List<ProfileDto> = emptyList(),
    val visibility: Visibility = Visibility.FAMILY,
    val allowed: List<MemberDto> = emptyList(),
    val titleError: String? = null,
    val dateError: String? = null,
    val error: String? = null,
    val uploading: Boolean = false,
    val progress: Float = 0f,
    // Data for the pickers
    val people: List<ProfileDto> = emptyList(),
    val peopleLoading: Boolean = false,
    val members: List<MemberDto> = emptyList(),
    val membersLoading: Boolean = false,
    val pickerError: String? = null,
)

@HiltViewModel
class UploadMemoryViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val memories: MemoryRepository,
    private val profiles: ProfileRepository,
    private val families: FamilyRepository,
) : ViewModel() {
    /** Set when editing an existing memory; null when adding a new photo. */
    private val editId: String? = savedState.toRoute<UploadMemoryRoute>().memoryId
    private val _state = MutableStateFlow(UploadState(isEdit = editId != null, loadingExisting = editId != null))
    val state = _state.asStateFlow()
    private val _done = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val done = _done.asSharedFlow()
    private var uploadJob: Job? = null

    init { if (editId != null) loadExisting(editId) }

    fun retryLoad() { editId?.let(::loadExisting) }

    private fun loadExisting(id: String) = viewModelScope.launch {
        _state.update { it.copy(loadingExisting = true, loadError = null) }
        memories.get(id)
            .onSuccess { m ->
                // Chosen viewers are stored as ids; look up their names for the summary line.
                val allowed = if (m.visibility == Visibility.SELECTED.api && m.allowedUserIds.isNotEmpty()) {
                    families.members().getOrNull().orEmpty().filter { it.id in m.allowedUserIds }
                } else emptyList()
                _state.update {
                    it.copy(
                        loadingExisting = false,
                        existingPhotoUrl = ApiUrls.memoryImage(m.id),
                        title = m.title,
                        date = PartialDate.toInput(m.takenDate),
                        description = m.description.orEmpty(),
                        tagged = m.tagged.map { t -> ProfileDto(id = t.id, familyId = m.familyId, fullName = t.fullName, hasPhoto = t.hasPhoto) },
                        visibility = Visibility.fromApi(m.visibility),
                        allowed = allowed,
                    )
                }
            }
            .onFailure { e -> _state.update { it.copy(loadingExisting = false, loadError = e.message) } }
    }

    fun onPhoto(uri: Uri?) { if (uri != null) _state.update { it.copy(photo = uri, error = null) } }
    fun onTitle(v: String) = _state.update { it.copy(title = v, titleError = null) }
    fun onDate(v: String) = _state.update { it.copy(date = v, dateError = null) }
    fun onDescription(v: String) = _state.update { it.copy(description = v) }
    fun untag(id: String) = _state.update { it.copy(tagged = it.tagged.filterNot { p -> p.id == id }) }
    fun setTagged(list: List<ProfileDto>) = _state.update { it.copy(tagged = list) }
    fun setVisibility(v: Visibility, allowed: List<MemberDto>) = _state.update { it.copy(visibility = v, allowed = allowed) }

    fun loadPeople() {
        if (_state.value.people.isNotEmpty()) return
        _state.update { it.copy(peopleLoading = true, pickerError = null) }
        viewModelScope.launch {
            profiles.list()
                .onSuccess { list -> _state.update { it.copy(people = list) } }
                .onFailure { e -> _state.update { it.copy(pickerError = e.message) } }
            _state.update { it.copy(peopleLoading = false) }
        }
    }

    fun loadMembers() {
        if (_state.value.members.isNotEmpty()) return
        _state.update { it.copy(membersLoading = true, pickerError = null) }
        viewModelScope.launch {
            families.members()
                .onSuccess { list -> _state.update { it.copy(members = list.filterNot { m -> m.isYou }) } }
                .onFailure { e -> _state.update { it.copy(pickerError = e.message) } }
            _state.update { it.copy(membersLoading = false) }
        }
    }

    fun save() {
        val s = _state.value
        if (s.uploading) return
        val photo = s.photo
        if (editId == null && photo == null) { _state.update { it.copy(error = "Please choose a photo.") }; return }
        val date = PartialDate.parse(s.date)
        val next = s.copy(
            titleError = if (s.title.isBlank()) "Please add a title, e.g. \"Grandparents' Wedding\"" else null,
            dateError = (date as? PartialDate.Parsed.Invalid)?.message,
            error = if (s.visibility == Visibility.SELECTED && s.allowed.isEmpty()) "Choose at least one person who can see this." else null,
        )
        if (next.titleError != null || next.dateError != null || next.error != null) { _state.value = next; return }

        _state.value = next.copy(uploading = true, progress = 0f)
        val takenDate = (date as PartialDate.Parsed.Ok).value
        val id = editId
        if (id != null) {
            uploadJob = viewModelScope.launch {
                memories.update(
                    id,
                    MemoryEdit(s.title, takenDate, s.description, s.tagged.map { it.id }, s.visibility, s.allowed.map { it.id }),
                )
                    .onSuccess { _done.emit(Unit) }
                    .onFailure { e -> _state.update { it.copy(error = e.message) } }
                _state.update { it.copy(uploading = false) }
            }
            return
        }
        uploadJob = viewModelScope.launch {
            memories.upload(
                NewMemory(
                    photo = photo!!,
                    title = s.title,
                    takenDate = takenDate,
                    description = s.description,
                    taggedProfileIds = s.tagged.map { it.id },
                    visibility = s.visibility,
                    allowedUserIds = s.allowed.map { it.id },
                ),
                onProgress = { p -> _state.update { it.copy(progress = p) } },
            )
                .onSuccess { _done.emit(Unit) }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(uploading = false) }
        }
    }
}

// ------------------------------------------------------------------ Screen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UploadMemoryScreen(onClose: () -> Unit, vm: UploadMemoryViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var showTagSheet by rememberSaveable { mutableStateOf(false) }
    var showVisibilitySheet by rememberSaveable { mutableStateOf(false) }
    var askedForPhoto by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null && vm.state.value.photo == null) onClose() // cancelled without choosing anything
        else vm.onPhoto(uri)
    }
    val pickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    // Open the photo picker straight away: choosing the photo is the first step.
    LaunchedEffect(Unit) { if (!askedForPhoto && !vm.state.value.isEdit) { askedForPhoto = true; pickPhoto() } }
    LaunchedEffect(Unit) { vm.done.collect { onClose() } }

    val hasChanges = s.title.isNotBlank() || s.description.isNotBlank() || s.tagged.isNotEmpty()
    val tryClose: () -> Unit = {
        if (!s.uploading) {
            if (hasChanges) { confirmDiscard = true } else { onClose() }
        }
    }
    BackHandler(enabled = s.uploading || hasChanges) { tryClose() }

    Scaffold(
        topBar = {
            VaultTopBar(
                when { s.uploading -> "Saving memory…"; s.isEdit -> "Edit Memory"; else -> "Add Memory" },
                onBack = tryClose, closeIcon = true, backEnabled = !s.uploading,
            )
        },
        bottomBar = {
            Column(Modifier.background(Vault.Cream).navigationBarsPadding().imePadding().padding(16.dp)) {
                if (s.loadingExisting || s.loadError != null) {
                    Unit
                } else if (s.isEdit) {
                    PrimaryButton("Save Changes", onClick = vm::save, icon = Icons.Filled.Check, loading = s.uploading, loadingText = "Saving…")
                } else if (s.uploading) {
                    Surface(shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(2.dp, Vault.Teal)) {
                        Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(16.dp), color = Vault.Teal, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Uploading…", style = MaterialTheme.typography.labelMedium, color = Vault.Teal, modifier = Modifier.weight(1f))
                                Text("${(s.progress * 100).toInt()}%", style = MaterialTheme.typography.titleSmall, color = Vault.Teal)
                            }
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { s.progress },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                                color = Vault.Teal, trackColor = Vault.Parchment,
                            )
                        }
                    }
                    Text(
                        "Please keep the app open while uploading",
                        style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                } else {
                    PrimaryButton("Save Memory", onClick = vm::save, icon = Icons.Filled.Check, enabled = s.photo != null)
                }
            }
        },
        containerColor = Vault.Cream,
    ) { padding ->
        if (s.loadingExisting) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            return@Scaffold
        }
        s.loadError?.let { err ->
            com.example.familyvault.ui.components.MessageState(
                "Couldn't open this memory", err, actionText = "Try again", onAction = vm::retryLoad,
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Photo preview
            Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(18.dp)).background(Vault.Parchment).border(1.dp, Vault.Border, RoundedCornerShape(18.dp))) {
                if (s.photo != null || s.existingPhotoUrl != null) {
                    AsyncImage(model = s.photo ?: s.existingPhotoUrl, contentDescription = "Selected photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (s.uploading) Box(Modifier.fillMaxSize().background(Vault.Ink.copy(alpha = 0.35f)))
                } else {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.Image, null, tint = Vault.InkMuted, modifier = Modifier.size(40.dp))
                        Text("No photo chosen", style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted)
                    }
                }
                // The photo itself can't be swapped after upload (originals are preserved).
                if (!s.uploading && !s.isEdit) {
                    Surface(
                        onClick = pickPhoto, shape = RoundedCornerShape(50), color = Color.White, border = BorderStroke(1.dp, Vault.Border),
                        shadowElevation = 2.dp, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                    ) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Image, null, tint = Vault.Teal, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (s.photo == null) "Choose photo" else "Change photo", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            VaultTextField(
                value = s.title, onValueChange = vm::onTitle, label = "Memory title", tag = FieldTag.Required,
                placeholder = "e.g. Grandparents' Wedding", error = s.titleError, enabled = !s.uploading,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            VaultTextField(
                value = s.date, onValueChange = vm::onDate, label = "When was this taken?", tag = FieldTag.Optional,
                placeholder = "e.g. 1985 or 14/08/1985", error = s.dateError, enabled = !s.uploading,
                helper = "Just the year is fine — no exact date needed.",
                trailing = { Icon(Icons.Outlined.CalendarMonth, null, tint = Vault.InkMuted) },
            )

            // Who's in this photo?
            Column {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text("Who's in this photo?", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    if (s.tagged.isNotEmpty()) Text("${s.tagged.size} tagged", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.tagged.forEach { p ->
                        Surface(shape = RoundedCornerShape(50), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
                            Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                PersonAvatar(p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null, size = 30.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(p.fullName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                androidx.compose.material3.IconButton(onClick = { vm.untag(p.id) }, enabled = !s.uploading, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove ${p.fullName}", modifier = Modifier.size(18.dp), tint = Vault.InkSecondary)
                                }
                            }
                        }
                    }
                    Surface(
                        onClick = { vm.loadPeople(); showTagSheet = true }, enabled = !s.uploading,
                        shape = RoundedCornerShape(50), color = Vault.TealSoft, border = BorderStroke(1.dp, Vault.TealSoftBorder),
                    ) {
                        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Add, null, tint = Vault.Teal, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tag people", style = MaterialTheme.typography.labelMedium, color = Vault.Teal)
                        }
                    }
                }
            }

            VaultTextField(
                value = s.description, onValueChange = vm::onDescription, label = "Story or caption", tag = FieldTag.Optional,
                placeholder = "What was happening? Who was there? Memories shared by elders…",
                singleLine = false, minLines = 3, enabled = !s.uploading,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            // Who can see this?
            Column {
                Text("Who can see this?", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 8.dp))
                Surface(
                    onClick = { showVisibilitySheet = true }, enabled = !s.uploading,
                    shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Vault.TealSoft), contentAlignment = Alignment.Center) {
                            Icon(visibilityIcon(s.visibility), null, tint = Vault.Teal, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.visibility.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                when (s.visibility) {
                                    Visibility.SELECTED -> if (s.allowed.isEmpty()) "Tap to choose people" else s.allowed.joinToString { it.displayName }
                                    else -> s.visibility.explanation
                                },
                                style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Change", tint = Vault.InkMuted)
                    }
                }
            }

            s.error?.let { InfoNote(it, tone = NoteTone.Error) }
            InfoNote(
                if (s.isEdit) "Only you can change this memory, because you added it."
                else "Your photo is uploaded in its original quality and only the people you chose can see it.",
                icon = Icons.Outlined.Lock, tone = NoteTone.Success,
            )
        }
    }

    if (showTagSheet) {
        TagPeopleSheet(
            people = s.people, loading = s.peopleLoading, error = s.pickerError, initiallySelected = s.tagged.map { it.id }.toSet(),
            onDone = { vm.setTagged(it); showTagSheet = false }, onDismiss = { showTagSheet = false },
        )
    }
    if (showVisibilitySheet) {
        VisibilitySheet(
            current = s.visibility, currentAllowed = s.allowed.map { it.id }.toSet(),
            members = s.members, membersLoading = s.membersLoading, error = s.pickerError,
            loadMembers = vm::loadMembers,
            onDone = { v, allowed -> vm.setVisibility(v, allowed); showVisibilitySheet = false },
            onDismiss = { showVisibilitySheet = false },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = Vault.Cream,
            title = { Text(if (s.isEdit) "Discard your changes?" else "Discard this memory?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    if (s.isEdit) "The memory stays as it was before." else "The details you typed will be lost.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onClose() }, modifier = Modifier.height(48.dp)) {
                    Text("Discard", style = MaterialTheme.typography.labelLarge, color = Vault.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }, modifier = Modifier.height(48.dp)) {
                    Text("Keep editing", style = MaterialTheme.typography.labelLarge, color = Vault.Teal)
                }
            },
        )
    }
}

fun visibilityIcon(v: Visibility): ImageVector = when (v) {
    Visibility.FAMILY -> Icons.Outlined.Groups
    Visibility.SELECTED -> Icons.Outlined.People
    Visibility.ONLY_ME -> Icons.Outlined.Lock
}

// ------------------------------------------------------------------ Tag people sheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagPeopleSheet(
    people: List<ProfileDto>,
    loading: Boolean,
    error: String?,
    initiallySelected: Set<String>,
    onDone: (List<ProfileDto>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(initiallySelected) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(people, query) { people.filter { it.fullName.contains(query.trim(), ignoreCase = true) } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Vault.Cream) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("Who's in this photo?", style = MaterialTheme.typography.headlineSmall)
                Text("Select everyone who appears in this memory", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                Spacer(Modifier.height(12.dp))
                SearchField(query, { query = it }, "Search relatives by name…")
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${selected.size} selected", style = MaterialTheme.typography.labelSmall, color = Vault.InkSecondary, modifier = Modifier.weight(1f))
                    if (selected.isNotEmpty()) TextButton(onClick = { selected = emptySet() }) {
                        Text("Clear all", style = MaterialTheme.typography.labelSmall, color = Vault.Terracotta)
                    }
                }
            }
            when {
                loading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
                error != null && people.isEmpty() -> InfoNote(error, tone = NoteTone.Error, modifier = Modifier.padding(20.dp))
                people.isEmpty() -> Text(
                    "No one has been added to the family yet. Add people from the People tab, then tag them here.",
                    style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary, modifier = Modifier.padding(20.dp),
                )
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(filtered, key = { it.id }) { p ->
                        val checked = p.id in selected
                        val toggle = { selected = if (checked) selected - p.id else selected + p.id }
                        Surface(onClick = toggle, color = Color.Transparent) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                PersonAvatar(p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null, size = 48.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.fullName, style = MaterialTheme.typography.titleSmall)
                                    PartialDate.lifeSpan(p.birthDate, p.deathDate, p.isDeceased)?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                                    }
                                }
                                Checkbox(
                                    checked = checked, onCheckedChange = { toggle() },
                                    colors = CheckboxDefaults.colors(checkedColor = Vault.Teal),
                                )
                            }
                        }
                    }
                }
            }
            Box(Modifier.padding(20.dp)) {
                PrimaryButton(
                    if (selected.isEmpty()) "Done" else "Done (${selected.size} selected)",
                    onClick = { onDone(people.filter { it.id in selected }) },
                    icon = Icons.Filled.Check,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Visibility sheet

/** Shared with Voice & Stories ("Who can listen?"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisibilitySheet(
    current: Visibility,
    currentAllowed: Set<String>,
    members: List<MemberDto>,
    membersLoading: Boolean,
    error: String?,
    loadMembers: () -> Unit,
    onDone: (Visibility, List<MemberDto>) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Who can see this?",
) {
    var choice by remember { mutableStateOf(current) }
    var allowed by remember { mutableStateOf(currentAllowed) }
    LaunchedEffect(choice) { if (choice == Visibility.SELECTED) loadMembers() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Vault.Cream) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(Visibility.FAMILY, Visibility.SELECTED, Visibility.ONLY_ME).forEach { v ->
                    val isOn = choice == v
                    Surface(
                        onClick = { choice = v },
                        shape = RoundedCornerShape(16.dp), color = if (isOn) Vault.TealSoft else Color.White,
                        border = BorderStroke(if (isOn) 2.dp else 1.dp, if (isOn) Vault.Teal else Vault.Border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(visibilityIcon(v), null, tint = Vault.Teal)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(v.label, style = MaterialTheme.typography.titleSmall)
                                Text(v.explanation, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                            }
                            RadioButton(selected = isOn, onClick = { choice = v }, colors = RadioButtonDefaults.colors(selectedColor = Vault.Teal))
                        }
                    }
                }
            }
            if (choice == Visibility.SELECTED) {
                Spacer(Modifier.height(16.dp))
                Text("Choose people", style = MaterialTheme.typography.labelMedium)
                Text("Only family members with an account can be chosen.", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted)
                Spacer(Modifier.height(6.dp))
                when {
                    membersLoading -> Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
                    error != null && members.isEmpty() -> InfoNote(error, tone = NoteTone.Error)
                    members.isEmpty() -> Text(
                        "You're the only member so far. Invite relatives first, then you can share with them.",
                        style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary,
                    )
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                        items(members, key = { it.id }) { m ->
                            val checked = m.id in allowed
                            val toggle = { allowed = if (checked) allowed - m.id else allowed + m.id }
                            Surface(onClick = toggle, color = Color.Transparent) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                                    PersonAvatar(m.displayName, null, size = 40.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Text(m.displayName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                                    Checkbox(checked = checked, onCheckedChange = { toggle() }, colors = CheckboxDefaults.colors(checkedColor = Vault.Teal))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                "Done",
                onClick = { onDone(choice, if (choice == Visibility.SELECTED) members.filter { it.id in allowed } else emptyList()) },
                enabled = choice != Visibility.SELECTED || allowed.isNotEmpty(),
                icon = Icons.Filled.Check,
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) },
        leadingIcon = { Icon(Icons.Filled.Search, null, tint = Vault.InkSecondary) },
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border,
            focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
