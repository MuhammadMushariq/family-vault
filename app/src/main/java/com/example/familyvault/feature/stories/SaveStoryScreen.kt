package com.example.familyvault.feature.stories

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import com.example.familyvault.core.audio.StoryPlayer
import com.example.familyvault.core.audio.formatDuration
import com.example.familyvault.core.network.MemberDto
import com.example.familyvault.core.network.ProfileDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.data.ProfileRepository
import com.example.familyvault.data.StoryCategory
import com.example.familyvault.data.StoryInput
import com.example.familyvault.data.StoryRepository
import com.example.familyvault.data.Visibility
import com.example.familyvault.feature.memory.VisibilitySheet
import com.example.familyvault.feature.memory.visibilityIcon
import com.example.familyvault.navigation.SaveStoryRoute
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

// ------------------------------------------------------------------ State

data class SaveStoryState(
    val isEdit: Boolean = false,
    val loadingExisting: Boolean = false,
    val loadError: String? = null,
    val durationSec: Int = 0,
    val title: String = "",
    val speaker: ProfileDto? = null,
    val category: StoryCategory? = null,
    val date: String = "",
    val location: String = "",
    val description: String = "",
    val visibility: Visibility = Visibility.FAMILY,
    val allowed: List<MemberDto> = emptyList(),
    val titleError: String? = null,
    val dateError: String? = null,
    val error: String? = null,
    val saving: Boolean = false,
    val progress: Float = 0f,
    // Preview playback (new recordings only)
    val previewPlaying: Boolean = false,
    val previewPosMs: Int = 0,
    // Pickers
    val people: List<ProfileDto> = emptyList(),
    val peopleLoading: Boolean = false,
    val members: List<MemberDto> = emptyList(),
    val membersLoading: Boolean = false,
    val pickerError: String? = null,
)

@HiltViewModel
class SaveStoryViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val stories: StoryRepository,
    private val profiles: ProfileRepository,
    private val families: FamilyRepository,
) : ViewModel() {
    private val route = savedState.toRoute<SaveStoryRoute>()
    private val editId = route.recordingId
    private val file = route.filePath?.let(::File)
    private val waveform = route.waveform.split(",").mapNotNull { it.trim().toIntOrNull() }

    private val _state = MutableStateFlow(
        SaveStoryState(
            isEdit = editId != null,
            loadingExisting = editId != null,
            durationSec = route.durationSec,
            // New recordings are dated today; it can be changed (e.g. an old cassette).
            date = if (editId == null) PartialDate.toInput(LocalDate.now().toString()) else "",
        ),
    )
    val state = _state.asStateFlow()
    private val _done = MutableSharedFlow<String>(extraBufferCapacity = 1)
    /** Emits the saved story's id. */
    val done = _done.asSharedFlow()

    private val player = StoryPlayer()
    private var previewJob: Job? = null

    init {
        loadPeople()
        if (editId != null) loadExisting(editId)
        else file?.takeIf { it.exists() }?.let { f -> runCatching { player.load(f) } }
        player.onCompleted = { _state.update { it.copy(previewPlaying = false, previewPosMs = 0) } }
    }

    private fun loadPeople() = viewModelScope.launch {
        _state.update { it.copy(peopleLoading = true) }
        profiles.list()
            .onSuccess { list -> _state.update { s -> s.copy(people = list, speaker = s.speaker ?: list.firstOrNull { it.id == route.speakerId }) } }
            .onFailure { e -> _state.update { it.copy(pickerError = e.message) } }
        _state.update { it.copy(peopleLoading = false) }
    }

    fun retryLoad() { editId?.let(::loadExisting) }

    private fun loadExisting(id: String) = viewModelScope.launch {
        _state.update { it.copy(loadingExisting = true, loadError = null) }
        stories.get(id)
            .onSuccess { r ->
                val allowed = if (r.visibility == Visibility.SELECTED.api && r.allowedUserIds.isNotEmpty()) {
                    families.members().getOrNull().orEmpty().filter { it.id in r.allowedUserIds }
                } else emptyList()
                _state.update {
                    it.copy(
                        loadingExisting = false,
                        durationSec = r.durationSec,
                        title = r.title,
                        speaker = r.speaker?.let { sp -> ProfileDto(id = sp.id, familyId = r.familyId, fullName = sp.fullName, hasPhoto = sp.hasPhoto, updatedAt = sp.updatedAt, birthDate = sp.birthDate, deathDate = sp.deathDate, isDeceased = sp.isDeceased) },
                        category = StoryCategory.from(r.category),
                        date = PartialDate.toInput(r.recordedDate),
                        location = r.location.orEmpty(),
                        description = r.description.orEmpty(),
                        visibility = Visibility.fromApi(r.visibility),
                        allowed = allowed,
                    )
                }
            }
            .onFailure { e -> _state.update { it.copy(loadingExisting = false, loadError = e.message) } }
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

    fun onTitle(v: String) = _state.update { it.copy(title = v, titleError = null) }
    fun onDate(v: String) = _state.update { it.copy(date = v, dateError = null) }
    fun onLocation(v: String) = _state.update { it.copy(location = v) }
    fun onDescription(v: String) = _state.update { it.copy(description = v) }
    fun setSpeaker(p: ProfileDto?) = _state.update { it.copy(speaker = p) }
    fun toggleCategory(c: StoryCategory) = _state.update { it.copy(category = if (it.category == c) null else c) }
    fun setVisibility(v: Visibility, allowed: List<MemberDto>) = _state.update { it.copy(visibility = v, allowed = allowed) }

    fun togglePreview() {
        if (player.isPlaying) {
            player.pause()
            previewJob?.cancel()
            _state.update { it.copy(previewPlaying = false) }
        } else {
            player.play()
            _state.update { it.copy(previewPlaying = true) }
            previewJob?.cancel()
            previewJob = viewModelScope.launch {
                while (isActive) { _state.update { it.copy(previewPosMs = player.positionMs) }; delay(250) }
            }
        }
    }

    fun stopPreview() {
        player.pause()
        previewJob?.cancel()
        _state.update { it.copy(previewPlaying = false) }
    }

    fun save() {
        val s = _state.value
        if (s.saving) return
        val date = PartialDate.parse(s.date)
        val next = s.copy(
            titleError = if (s.title.isBlank()) "Please add a title, e.g. \"My Childhood in the Village\"" else null,
            dateError = (date as? PartialDate.Parsed.Invalid)?.message,
            error = if (s.visibility == Visibility.SELECTED && s.allowed.isEmpty()) "Choose at least one person who can listen." else null,
        )
        if (next.titleError != null || next.dateError != null || next.error != null) { _state.value = next; return }
        stopPreview()
        val input = StoryInput(
            title = s.title, description = s.description, category = s.category, speakerProfileId = s.speaker?.id,
            recordedDate = (date as PartialDate.Parsed.Ok).value, location = s.location,
            visibility = s.visibility, allowedUserIds = s.allowed.map { it.id },
        )
        _state.value = next.copy(saving = true, progress = 0f)
        val id = editId
        viewModelScope.launch {
            val result = if (id != null) stories.update(id, input)
            else {
                val f = file
                if (f == null || !f.exists()) {
                    _state.update { it.copy(saving = false, error = "The recording file is missing. Please record again.") }
                    return@launch
                }
                stories.upload(f, s.durationSec, waveform, input) { p -> _state.update { it.copy(progress = p) } }
            }
            result
                .onSuccess { r ->
                    if (editId == null) file?.delete() // uploaded safely; free the space on the phone
                    _done.emit(r.id)
                }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(saving = false) }
        }
    }

    /** Called when the user chooses to throw a new recording away. */
    fun discardRecording() {
        stopPreview()
        if (editId == null) file?.delete()
    }

    override fun onCleared() {
        player.release()
    }
}

// ------------------------------------------------------------------ Screen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaveStoryScreen(
    onSaved: (String) -> Unit,
    onClose: () -> Unit,
    vm: SaveStoryViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    var showSpeakers by remember { mutableStateOf(false) }
    var showVisibility by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.done.collect(onSaved) }
    DisposableEffect(Unit) { onDispose { vm.stopPreview() } }

    val tryClose: () -> Unit = {
        if (!s.saving) {
            if (s.isEdit) onClose() else { confirmDiscard = true }
        }
    }
    BackHandler { tryClose() }

    Scaffold(
        topBar = { VaultTopBar(if (s.isEdit) "Edit story" else "Save your story", onBack = tryClose, backEnabled = !s.saving) },
        bottomBar = {
            if (!s.loadingExisting && s.loadError == null) {
                Column(Modifier.background(Color.White).navigationBarsPadding().imePadding().padding(16.dp)) {
                    if (s.saving && !s.isEdit) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Uploading story…", style = MaterialTheme.typography.labelMedium, color = Vault.Teal, modifier = Modifier.weight(1f))
                            Text("${(s.progress * 100).toInt()}%", style = MaterialTheme.typography.titleSmall, color = Vault.Teal)
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { s.progress }, color = Vault.Teal, trackColor = Vault.Parchment,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        )
                        Text(
                            "Please keep the app open while uploading", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                    } else {
                        PrimaryButton(
                            if (s.isEdit) "Save Changes" else "Save Story",
                            onClick = vm::save, loading = s.saving, loadingText = "Saving…", icon = Icons.Filled.Check,
                        )
                    }
                }
            }
        },
        containerColor = Vault.Cream,
    ) { padding ->
        if (s.loadingExisting) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            return@Scaffold
        }
        s.loadError?.let {
            MessageState("Couldn't open this story", it, icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = vm::retryLoad, modifier = Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Listen back before saving (new recordings only)
            Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!s.isEdit) {
                        Surface(onClick = vm::togglePreview, enabled = !s.saving, shape = CircleShape, color = Vault.Teal, modifier = Modifier.size(52.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (s.previewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (s.previewPlaying) "Pause" else "Listen back", tint = Color.White, modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (s.isEdit) "Recording" else "Listen back before saving", style = MaterialTheme.typography.labelMedium)
                        val progress = if (s.durationSec > 0) (s.previewPosMs / 1000f / s.durationSec).coerceIn(0f, 1f) else 0f
                        if (!s.isEdit) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { progress }, color = Vault.Teal, trackColor = Vault.Parchment,
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        formatDuration(s.durationSec), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Vault.Teal,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Vault.Parchment).padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            VaultTextField(
                value = s.title, onValueChange = vm::onTitle, label = "Story title", tag = FieldTag.Required,
                placeholder = "e.g. My Childhood in the Village", error = s.titleError, enabled = !s.saving,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Column {
                Text("Speaker", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 6.dp))
                SpeakerChip(s.speaker, onChange = { showSpeakers = true }, enabled = !s.saving)
            }

            Column {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text("Category", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Text("Optional", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal), color = Vault.InkMuted)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StoryCategory.entries.forEach { c ->
                        val on = s.category == c
                        FilterChip(
                            selected = on, onClick = { vm.toggleCategory(c) }, enabled = !s.saving,
                            label = { Text(c.label, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = if (on) { { Icon(Icons.Filled.Check, null, modifier = Modifier.size(18.dp)) } } else null,
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.White, selectedContainerColor = Vault.Teal,
                                selectedLabelColor = Color.White, selectedLeadingIconColor = Color.White,
                            ),
                            modifier = Modifier.heightIn(min = 44.dp),
                        )
                    }
                }
            }

            VaultTextField(
                value = s.date, onValueChange = vm::onDate, label = "Recording date", tag = FieldTag.Optional,
                placeholder = "e.g. 28/11/2026 or 1998", error = s.dateError, enabled = !s.saving,
                helper = "Recording an old tape? Put the year it was made.",
                trailing = { Icon(Icons.Outlined.CalendarMonth, null, tint = Vault.InkMuted) },
            )
            VaultTextField(
                value = s.location, onValueChange = vm::onLocation, label = "Location", tag = FieldTag.Optional,
                placeholder = "e.g. Lahore, Pakistan", enabled = !s.saving,
                trailing = { Icon(Icons.Outlined.LocationOn, null, tint = Vault.InkMuted) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            VaultTextField(
                value = s.description, onValueChange = vm::onDescription, label = "About this story", tag = FieldTag.Optional,
                placeholder = "What is it about? Who was in the room?",
                singleLine = false, minLines = 3, enabled = !s.saving,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Column {
                Text("Who can listen?", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 8.dp))
                Surface(
                    onClick = { showVisibility = true }, enabled = !s.saving,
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
                                if (s.visibility == Visibility.SELECTED) s.allowed.joinToString { it.displayName }.ifEmpty { "Tap to choose people" }
                                else s.visibility.explanation.replace("see", "listen to"),
                                style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.Filled.KeyboardArrowDown, "Change", tint = Vault.InkMuted)
                    }
                }
            }

            s.error?.let { InfoNote(it, tone = NoteTone.Error) }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showSpeakers) {
        SpeakerSheet(
            people = s.people, loading = s.peopleLoading, error = s.pickerError, selectedId = s.speaker?.id,
            onPick = { vm.setSpeaker(it); showSpeakers = false }, onDismiss = { showSpeakers = false },
        )
    }
    if (showVisibility) {
        VisibilitySheet(
            current = s.visibility, currentAllowed = s.allowed.map { it.id }.toSet(),
            members = s.members, membersLoading = s.membersLoading, error = s.pickerError,
            loadMembers = vm::loadMembers,
            onDone = { v, allowed -> vm.setVisibility(v, allowed); showVisibility = false },
            onDismiss = { showVisibility = false },
            title = "Who can listen?",
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard this recording?",
            text = "It hasn't been saved yet. If you leave now, the recording will be deleted.",
            confirm = "Discard",
            onConfirm = { confirmDiscard = false; vm.discardRecording(); onClose() },
            onDismiss = { confirmDiscard = false },
        )
    }
}
