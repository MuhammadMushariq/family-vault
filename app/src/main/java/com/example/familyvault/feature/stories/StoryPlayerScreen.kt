package com.example.familyvault.feature.stories

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil.compose.SubcomposeAsyncImage
import com.example.familyvault.core.audio.StoryPlayer
import com.example.familyvault.core.audio.formatDuration
import com.example.familyvault.core.audio.placeholderWaveform
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.RecordingDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.StoryCategory
import com.example.familyvault.data.StoryRepository
import com.example.familyvault.data.Visibility
import com.example.familyvault.navigation.StoryPlayerRoute
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.components.initials
import com.example.familyvault.ui.theme.Fraunces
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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

// ------------------------------------------------------------------ State

data class PlayerState(
    val story: RecordingDto? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val preparing: Boolean = false,      // downloading the audio
    val prepareProgress: Float = 0f,
    val ready: Boolean = false,
    val playing: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val speed: Float = 1f,
    val busy: Boolean = false,           // deleting / downloading / saving transcript
)

sealed interface PlayerEvent {
    data object Deleted : PlayerEvent
    data class Message(val text: String) : PlayerEvent
}

private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f)

@HiltViewModel
class StoryPlayerViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val stories: StoryRepository,
) : ViewModel() {
    val storyId: String = savedState.toRoute<StoryPlayerRoute>().recordingId
    private val _state = MutableStateFlow(PlayerState())
    val state = _state.asStateFlow()
    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()
    private val player = StoryPlayer()
    private var ticker: Job? = null

    init {
        load()
        // After "Edit details" or a transcript change, show the new text (audio stays loaded).
        viewModelScope.launch {
            stories.changes.collect {
                stories.get(storyId).onSuccess { r -> _state.update { it.copy(story = r) } }
            }
        }
        player.onCompleted = {
            ticker?.cancel()
            _state.update { it.copy(playing = false, positionMs = it.durationMs) }
        }
    }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true, error = null) }
        stories.get(storyId)
            .onSuccess { r ->
                _state.update { it.copy(story = r, loading = false) }
                prepare(r)
            }
            .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
    }

    private suspend fun prepare(r: RecordingDto) {
        _state.update { it.copy(preparing = true, prepareProgress = 0f, error = null) }
        stories.audioFile(r) { p -> _state.update { it.copy(prepareProgress = p) } }
            .onSuccess { file ->
                runCatching { player.load(file) }
                    .onSuccess { _state.update { it.copy(preparing = false, ready = true, durationMs = player.durationMs.takeIf { d -> d > 0 } ?: r.durationSec * 1000) } }
                    .onFailure { _state.update { it.copy(preparing = false, error = "This recording can't be played on this phone.") } }
            }
            .onFailure { e -> _state.update { it.copy(preparing = false, error = e.message) } }
    }

    fun retryPrepare() = viewModelScope.launch { _state.value.story?.let { prepare(it) } ?: load() }

    fun togglePlay() {
        val s = _state.value
        if (!s.ready) return
        if (s.playing) pause() else {
            if (s.positionMs >= s.durationMs - 300) player.seekTo(0) // finished: start again
            player.play(s.speed)
            _state.update { it.copy(playing = true) }
            ticker?.cancel()
            ticker = viewModelScope.launch {
                while (isActive) { _state.update { it.copy(positionMs = player.positionMs) }; delay(200) }
            }
        }
    }

    fun pause() {
        player.pause()
        ticker?.cancel()
        _state.update { it.copy(playing = false, positionMs = player.positionMs) }
    }

    fun seekTo(fraction: Float) {
        val s = _state.value
        if (!s.ready) return
        val ms = (fraction.coerceIn(0f, 1f) * s.durationMs).toInt()
        player.seekTo(ms)
        _state.update { it.copy(positionMs = ms) }
    }

    fun skip(seconds: Int) {
        val s = _state.value
        if (!s.ready) return
        val ms = (s.positionMs + seconds * 1000).coerceIn(0, s.durationMs)
        player.seekTo(ms)
        _state.update { it.copy(positionMs = ms) }
    }

    fun cycleSpeed() {
        val next = SPEEDS[(SPEEDS.indexOf(_state.value.speed) + 1) % SPEEDS.size]
        player.setSpeed(next)
        _state.update { it.copy(speed = next) }
    }

    fun saveTranscript(text: String, done: () -> Unit) = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        stories.updateTranscript(storyId, text)
            .onSuccess { r -> _state.update { it.copy(story = r) }; done(); _events.emit(PlayerEvent.Message("Transcript saved")) }
            .onFailure { e -> _events.emit(PlayerEvent.Message(e.message ?: "Couldn't save the transcript.")) }
        _state.update { it.copy(busy = false) }
    }

    fun delete() = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        pause()
        stories.delete(storyId)
            .onSuccess { _events.emit(PlayerEvent.Deleted) }
            .onFailure { e -> _events.emit(PlayerEvent.Message(e.message ?: "Couldn't delete. Please try again.")) }
        _state.update { it.copy(busy = false) }
    }

    fun download() = viewModelScope.launch {
        val r = _state.value.story ?: return@launch
        _state.update { it.copy(busy = true) }
        stories.saveToDownloads(r)
            .onSuccess { _events.emit(PlayerEvent.Message("Saved to Downloads › Family Vault")) }
            .onFailure { e -> _events.emit(PlayerEvent.Message(e.message ?: "Couldn't save the recording.")) }
        _state.update { it.copy(busy = false) }
    }

    override fun onCleared() {
        ticker?.cancel()
        player.release()
    }
}

// ------------------------------------------------------------------ Screen

@Composable
fun StoryPlayerScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    vm: StoryPlayerViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editingTranscript by remember { mutableStateOf(false) }
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                PlayerEvent.Deleted -> onBack()
                is PlayerEvent.Message -> snackbar.showSnackbar(e.text)
            }
        }
    }
    // Keep the screen on while listening; pause if the app goes to the background.
    DisposableEffect(s.playing) {
        view.keepScreenOn = s.playing
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) vm.pause() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    Scaffold(
        topBar = {
            VaultTopBar("Now Playing", onBack = onBack) {
                val r = s.story
                if (r != null) {
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.MoreVert, "More options") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = Color.White) {
                            // Only the person who added a story can change or delete it (agreed rule).
                            if (r.canEdit) {
                                PlayerMenuRow(Icons.Outlined.Edit, "Edit details", "Title, speaker, category…") { menuOpen = false; onEdit(r.id) }
                                PlayerMenuRow(Icons.Outlined.Description, if (r.transcript.isNullOrBlank()) "Add transcript" else "Edit transcript", "Type out what is said") {
                                    menuOpen = false; editingTranscript = true
                                }
                            }
                            PlayerMenuRow(Icons.Outlined.Download, "Download recording", "Save a copy to your phone") { menuOpen = false; vm.download() }
                            if (r.canEdit) {
                                HorizontalDivider(color = Vault.BorderLight, modifier = Modifier.padding(horizontal = 8.dp))
                                PlayerMenuRow(Icons.Outlined.Delete, "Delete", "Removes it for everyone", danger = true) { menuOpen = false; confirmDelete = true }
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = Vault.Cream,
    ) { padding ->
        val r = s.story
        when {
            s.loading && r == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            r == null -> MessageState(
                "Couldn't open this story", s.error ?: "It may have been deleted, or you no longer have access.",
                icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize().padding(padding),
            )
            else -> PlayerContent(
                r = r, s = s,
                onTogglePlay = vm::togglePlay, onSeek = vm::seekTo, onSkip = vm::skip, onSpeed = vm::cycleSpeed,
                onRetry = { vm.retryPrepare() }, onOpenPerson = onOpenPerson, onEditTranscript = { editingTranscript = true },
                modifier = Modifier.padding(padding),
            )
        }
    }

    val r = s.story
    if (confirmDelete && r != null) {
        ConfirmDialog(
            title = "Delete this story?",
            text = "\"${r.title}\" will be removed for everyone in the family.",
            confirm = "Delete", onConfirm = { confirmDelete = false; vm.delete() }, onDismiss = { confirmDelete = false },
        )
    }
    if (editingTranscript && r != null) {
        TranscriptEditor(
            initial = r.transcript.orEmpty(), saving = s.busy,
            onSave = { text -> vm.saveTranscript(text) { editingTranscript = false } },
            onDismiss = { editingTranscript = false },
        )
    }
}

@Composable
private fun PlayerMenuRow(icon: ImageVector, title: String, subtitle: String, danger: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Column {
                Text(title, style = MaterialTheme.typography.labelMedium, color = if (danger) Vault.Error else Vault.Ink)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = if (danger) Vault.Error.copy(alpha = 0.75f) else Vault.InkSecondary)
            }
        },
        leadingIcon = {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(if (danger) Vault.ErrorBg else Vault.TealSoft), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = if (danger) Vault.Error else Vault.Teal, modifier = Modifier.size(20.dp))
            }
        },
        onClick = onClick,
        modifier = Modifier.heightIn(min = 60.dp).widthIn(min = 250.dp),
    )
}

@Composable
private fun PlayerContent(
    r: RecordingDto,
    s: PlayerState,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSkip: (Int) -> Unit,
    onSpeed: () -> Unit,
    onRetry: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onEditTranscript: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Speaker portrait
        val sp = r.speaker
        Box(Modifier.size(176.dp).clip(RoundedCornerShape(28.dp)).background(Vault.Parchment).border(4.dp, Color.White, RoundedCornerShape(28.dp))) {
            val name = sp?.fullName ?: r.title
            val fallback: @Composable () -> Unit = {
                Box(Modifier.fillMaxSize().background(Vault.TealSoft), contentAlignment = Alignment.Center) {
                    Text(initials(name), fontFamily = Fraunces, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.displaySmall, color = Vault.Teal)
                }
            }
            if (sp?.hasPhoto == true) SubcomposeAsyncImage(
                model = ApiUrls.profilePhoto(sp.id, sp.updatedAt), contentDescription = sp.fullName, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(), error = { fallback() }, loading = { Box(Modifier.fillMaxSize().background(Vault.Parchment)) },
            ) else fallback()
            sp?.let { PartialDate.lifeSpan(it.birthDate, it.deathDate, it.isDeceased) }?.replace(Regex(" \\(Age \\d+\\)"), "")?.let {
                Text(
                    it, style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }

        // Title + who / when / where
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CategoryPill(StoryCategory.from(r.category))
            Spacer(Modifier.height(6.dp))
            Text(r.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (sp != null) {
                    Text(
                        sp.fullName, style = MaterialTheme.typography.labelMedium, color = Vault.Teal,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Open profile") { onOpenPerson(sp.id) }.padding(4.dp),
                    )
                }
                val rest = listOfNotNull(PartialDate.display(r.recordedDate), r.location).joinToString(" · ")
                if (rest.isNotEmpty()) Text((if (sp != null) "· " else "") + rest, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
            }
        }

        // Waveform seek bar
        Surface(shape = RoundedCornerShape(20.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                val levels = remember(r.id, r.waveform) { r.waveform.ifEmpty { placeholderWaveform(r.id) }.let { w -> if (w.size > 60) com.example.familyvault.core.audio.downsampleWaveform(w, 60) else w } }
                val progress = if (s.durationMs > 0) s.positionMs.toFloat() / s.durationMs else 0f
                var width by remember { mutableFloatStateOf(1f) }
                WaveformBars(
                    levels = levels,
                    progress = progress,
                    modifier = Modifier.fillMaxWidth().height(64.dp)
                        .semantics { contentDescription = "Seek bar. Tap or drag to move through the story." }
                        .pointerInput(s.ready) {
                            width = size.width.toFloat()
                            detectTapGestures { pos -> if (s.ready) onSeek(pos.x / size.width) }
                        }
                        .pointerInput(s.ready) {
                            detectHorizontalDragGestures { change, _ -> if (s.ready) onSeek(change.position.x / size.width) }
                        },
                )
                Spacer(Modifier.height(8.dp))
                Row {
                    Text(formatDuration(s.positionMs / 1000), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Vault.Teal)
                    Spacer(Modifier.weight(1f))
                    Text(formatDuration(if (s.durationMs > 0) s.durationMs / 1000 else r.durationSec), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Vault.InkMuted)
                }
                if (s.preparing) {
                    Spacer(Modifier.height(10.dp))
                    Text("Getting the recording ready… ${(s.prepareProgress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { s.prepareProgress }, color = Vault.Teal, trackColor = Vault.Parchment,
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    )
                }
                if (!s.preparing && !s.ready && s.error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(s.error, style = MaterialTheme.typography.bodySmall, color = Vault.ErrorText)
                    TextButton(onClick = onRetry, modifier = Modifier.height(44.dp)) { Text("Try again", color = Vault.Teal, style = MaterialTheme.typography.labelMedium) }
                }
            }
        }

        // Controls: speed · −10 · play/pause · +10
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Surface(onClick = onSpeed, shape = RoundedCornerShape(50), color = Vault.Parchment, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.heightIn(min = 48.dp)) {
                Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text("${s.speed}×".replace(".0×", "×"), style = MaterialTheme.typography.labelMedium, modifier = Modifier.semantics { contentDescription = "Playback speed ${s.speed}" })
                }
            }
            RoundButton(Icons.Filled.Replay10, "Back 10 seconds", enabled = s.ready, size = 56) { onSkip(-10) }
            Surface(
                onClick = onTogglePlay, enabled = s.ready, shape = CircleShape, color = if (s.ready) Vault.Teal else Vault.Border,
                border = BorderStroke(3.dp, Color.White), shadowElevation = 6.dp, modifier = Modifier.size(80.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (s.preparing) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(32.dp))
                    else Icon(if (s.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (s.playing) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(44.dp))
                }
            }
            RoundButton(Icons.Filled.Forward10, "Forward 10 seconds", enabled = s.ready, size = 56) { onSkip(10) }
            Spacer(Modifier.width(56.dp)) // balances the speed chip so play stays centred
        }

        // About
        r.description?.let {
            Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("ABOUT THIS STORY", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Transcript
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (r.transcript.isNullOrBlank()) Vault.Parchment else Color.White,
            border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Description, null, tint = Vault.InkSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("WRITTEN TRANSCRIPT", style = MaterialTheme.typography.labelSmall, color = Vault.Ink, modifier = Modifier.weight(1f))
                    if (r.canEdit) {
                        TextButton(onClick = onEditTranscript, modifier = Modifier.height(40.dp)) {
                            Text(if (r.transcript.isNullOrBlank()) "+ Add" else "Edit", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                        }
                    }
                }
                Text(
                    r.transcript?.takeIf { it.isNotBlank() } ?: if (r.canEdit) "Not added yet. Typing out the story makes it searchable and easier to read for relatives who are hard of hearing."
                    else "Not added yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (r.transcript.isNullOrBlank()) Vault.InkMuted else Vault.Ink,
                )
            }
        }

        // Added by + who can listen
        HorizontalDivider(color = Vault.Border)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PersonAvatar(r.addedBy.displayName, null, size = 32.dp)
            Spacer(Modifier.width(10.dp))
            val added = runCatching { DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZoneId.systemDefault()).format(Instant.parse(r.createdAt)) }.getOrNull()
            Text(
                (if (r.isMine) "Added by you" else "Added by ${r.addedBy.displayName}") + (added?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
            )
        }
        val vis = Visibility.fromApi(r.visibility)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Vault.Parchment).border(1.dp, Vault.Border, RoundedCornerShape(14.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                when (vis) { Visibility.FAMILY -> Icons.Outlined.Groups; Visibility.SELECTED -> Icons.Outlined.People; Visibility.ONLY_ME -> Icons.Outlined.Lock },
                null, tint = Vault.Teal, modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                when (vis) {
                    Visibility.FAMILY -> "The entire family can listen"
                    Visibility.SELECTED -> if (r.isMine) "You and ${r.allowedUserIds.size} chosen ${if (r.allowedUserIds.size == 1) "person" else "people"} can listen" else "Shared with selected people, including you"
                    Visibility.ONLY_ME -> "Only you can listen"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        if (!r.canEdit) {
            Text("Only ${r.addedBy.displayName} can edit or delete this story.", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, enabled: Boolean, size: Int, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = enabled, shape = CircleShape, color = Color.White,
        border = BorderStroke(1.dp, Vault.Border), shadowElevation = 1.dp, modifier = Modifier.size(size.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = if (enabled) Vault.Ink else Vault.Border, modifier = Modifier.size(30.dp))
        }
    }
}

/** Full-screen editor for typing out what is said. */
@Composable
private fun TranscriptEditor(initial: String, saving: Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = { if (!saving) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = Vault.Cream, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Close, "Close") }
                    Text("Transcript", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                }
                Text(
                    "Type what is said in the recording. It doesn't need to be perfect.",
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    placeholder = { Text("When I was a boy, our village…", color = Vault.InkMuted) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border,
                        focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                    ),
                )
                PrimaryButton("Save Transcript", onClick = { onSave(text) }, loading = saving, loadingText = "Saving…")
            }
        }
    }
}
