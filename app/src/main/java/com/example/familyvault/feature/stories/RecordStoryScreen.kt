package com.example.familyvault.feature.stories

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.familyvault.core.audio.StoryRecorder
import com.example.familyvault.core.audio.downsampleWaveform
import com.example.familyvault.core.audio.formatDuration
import com.example.familyvault.core.network.ProfileDto
import com.example.familyvault.data.ProfileRepository
import com.example.familyvault.navigation.RecordStoryRoute
import com.example.familyvault.navigation.SaveStoryRoute
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.theme.Fraunces
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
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
import javax.inject.Inject

// ------------------------------------------------------------------ State

enum class RecState { Ready, Recording, Paused }

data class RecordUiState(
    val rec: RecState = RecState.Ready,
    val elapsedMs: Long = 0,
    val liveLevels: List<Int> = List(LIVE_BARS) { 0 },
    val speaker: ProfileDto? = null,
    val people: List<ProfileDto> = emptyList(),
    val peopleLoading: Boolean = false,
    val peopleError: String? = null,
    val promptIndex: Int = 0,
    val message: String? = null,
)

private const val LIVE_BARS = 32
private const val MAX_RECORDING_MS = 2 * 60 * 60 * 1000L // 2 hours

/** Gentle ideas to help someone start talking. */
val STORY_PROMPTS = listOf(
    "Tell us about the place where you grew up.",
    "What games did you play as a child?",
    "How did you meet your husband or wife?",
    "What was your wedding day like?",
    "Tell us about your parents. What were they like?",
    "What did your home smell like on Eid or a festival day?",
    "What was your first job?",
    "Which dish reminds you of your mother, and how was it made?",
    "What is a big event in history that you remember?",
    "What advice would you give your grandchildren?",
    "What is something you want the family never to forget?",
    "Tell us about a time you were very brave.",
    "What did school look like when you were young?",
    "What are you most proud of in your life?",
)

sealed interface RecordEvent {
    data class Finished(val route: SaveStoryRoute) : RecordEvent
}

@HiltViewModel
class RecordStoryViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val profiles: ProfileRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val presetSpeakerId = savedState.toRoute<RecordStoryRoute>().speakerId
    private val _state = MutableStateFlow(RecordUiState(promptIndex = STORY_PROMPTS.indices.random()))
    val state = _state.asStateFlow()
    private val _events = MutableSharedFlow<RecordEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    private val recorder = StoryRecorder(context)
    private val allLevels = ArrayList<Int>()
    private var ticker: Job? = null
    private var segmentStart = 0L     // when the current (unpaused) stretch began
    private var accumulatedMs = 0L    // time recorded before the current stretch

    init {
        loadPeople()
    }

    fun loadPeople() = viewModelScope.launch {
        _state.update { it.copy(peopleLoading = true, peopleError = null) }
        profiles.list()
            .onSuccess { list ->
                _state.update { s -> s.copy(people = list, speaker = s.speaker ?: list.firstOrNull { it.id == presetSpeakerId }) }
            }
            .onFailure { e -> _state.update { it.copy(peopleError = e.message) } }
        _state.update { it.copy(peopleLoading = false) }
    }

    fun setSpeaker(p: ProfileDto?) = _state.update { it.copy(speaker = p) }
    fun nextPrompt() = _state.update { it.copy(promptIndex = (it.promptIndex + 1) % STORY_PROMPTS.size) }
    fun clearMessage() = _state.update { it.copy(message = null) }

    fun start() {
        if (_state.value.rec != RecState.Ready) return
        val file = File(File(context.cacheDir, "recordings"), "story_${System.currentTimeMillis()}.m4a")
        try {
            recorder.start(file)
        } catch (e: Exception) {
            _state.update { it.copy(message = "The microphone couldn't start. Close other apps that use it (like calls) and try again.") }
            return
        }
        allLevels.clear()
        accumulatedMs = 0
        segmentStart = System.currentTimeMillis()
        _state.update { it.copy(rec = RecState.Recording, elapsedMs = 0, message = null) }
        startTicker()
    }

    fun pause(reason: String? = null) {
        if (_state.value.rec != RecState.Recording) return
        runCatching { recorder.pause() }
        accumulatedMs += System.currentTimeMillis() - segmentStart
        ticker?.cancel()
        _state.update { it.copy(rec = RecState.Paused, elapsedMs = accumulatedMs, message = reason) }
    }

    fun resume() {
        if (_state.value.rec != RecState.Paused) return
        runCatching { recorder.resume() }
        segmentStart = System.currentTimeMillis()
        _state.update { it.copy(rec = RecState.Recording, message = null) }
        startTicker()
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                val level = recorder.level()
                allLevels += level
                val elapsed = accumulatedMs + (System.currentTimeMillis() - segmentStart)
                _state.update { it.copy(elapsedMs = elapsed, liveLevels = (it.liveLevels + level).takeLast(LIVE_BARS)) }
                if (elapsed >= MAX_RECORDING_MS) { finish(); break }
                delay(120)
            }
        }
    }

    /** Stop and go to the save form. */
    fun finish() {
        val s = _state.value
        if (s.rec == RecState.Ready) return
        if (s.rec == RecState.Recording) accumulatedMs += System.currentTimeMillis() - segmentStart
        ticker?.cancel()
        val file = recorder.file
        val ok = recorder.stop()
        val durationSec = ((accumulatedMs + 500) / 1000).toInt()
        if (!ok || file == null || !file.exists() || durationSec < 2) {
            file?.delete()
            _state.update { RecordUiState(speaker = it.speaker, people = it.people, promptIndex = it.promptIndex, message = "That was too short to save. Tap the red button and speak for a little longer.") }
            return
        }
        _state.update { it.copy(rec = RecState.Ready, elapsedMs = 0, liveLevels = List(LIVE_BARS) { 0 }) }
        viewModelScope.launch {
            _events.emit(
                RecordEvent.Finished(
                    SaveStoryRoute(
                        filePath = file.absolutePath,
                        durationSec = durationSec,
                        waveform = downsampleWaveform(allLevels, 100).joinToString(","),
                        speakerId = s.speaker?.id,
                    ),
                ),
            )
        }
    }

    fun discard() {
        ticker?.cancel()
        val file = recorder.file
        recorder.release()
        file?.delete()
        _state.update { RecordUiState(speaker = it.speaker, people = it.people, promptIndex = it.promptIndex) }
    }

    override fun onCleared() {
        // Leaving without saving: nothing half-finished is kept.
        if (_state.value.rec != RecState.Ready) discard()
        recorder.release()
    }
}

// ------------------------------------------------------------------ Screen

private fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@Composable
fun RecordStoryScreen(
    onClose: () -> Unit,
    onFinished: (SaveStoryRoute) -> Unit,
    vm: RecordStoryViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var deniedForever by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        // Android stops showing the prompt after repeated "Don't allow": then only Settings can turn it on.
        val activity = context.findActivity()
        deniedForever = !granted && activity != null &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
    }
    // Re-check when coming back from Settings.
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            }
            // Android doesn't allow the microphone in the background, so pause safely.
            if (e == Lifecycle.Event.ON_STOP) vm.pause("Recording paused because the app was closed. Tap Resume to carry on.")
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    // Keep the screen on while recording, so the phone doesn't lock mid-story.
    DisposableEffect(s.rec) {
        view.keepScreenOn = s.rec != RecState.Ready
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(Unit) { vm.events.collect { e -> if (e is RecordEvent.Finished) onFinished(e.route) } }

    var showSpeakers by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    val busy = s.rec != RecState.Ready
    BackHandler(enabled = busy) { confirmLeave = true }

    Scaffold(
        topBar = { VaultTopBar(if (busy) "Recording" else "Record a Story", onBack = { if (busy) confirmLeave = true else onClose() }, closeIcon = true) },
        containerColor = Vault.Cream,
    ) { padding ->
        if (!hasPermission) {
            MicPermission(
                deniedForever = deniedForever,
                onAllow = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                onOpenSettings = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                },
                onNotNow = onClose,
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }

        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SpeakerChip(s.speaker, onChange = { showSpeakers = true })
            Spacer(Modifier.height(14.dp))

            // Idea card to help them start
            Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("AN IDEA TO START", style = MaterialTheme.typography.labelSmall, color = Vault.Terracotta, modifier = Modifier.weight(1f))
                        TextButton(onClick = vm::nextPrompt, modifier = Modifier.height(40.dp)) {
                            Icon(Icons.Outlined.Refresh, null, tint = Vault.Teal, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Next idea", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                        }
                    }
                    Text(
                        "“${STORY_PROMPTS[s.promptIndex]}”",
                        fontFamily = Fraunces, fontStyle = FontStyle.Italic, fontSize = 19.sp, lineHeight = 26.sp, color = Vault.Ink,
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
            // Live waveform
            WaveformBars(
                levels = if (s.rec == RecState.Ready) List(32) { 6 } else s.liveLevels,
                modifier = Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 8.dp),
                played = if (s.rec == RecState.Recording) Vault.Teal else Vault.Border,
                barWidth = 6.dp,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                formatDuration((s.elapsedMs / 1000).toInt()),
                fontFamily = Fraunces, fontSize = 52.sp, lineHeight = 58.sp, color = Vault.Ink,
                modifier = Modifier.semantics { contentDescription = "Recorded ${s.elapsedMs / 1000} seconds" },
            )
            Text(
                when (s.rec) {
                    RecState.Ready -> "Tap the red button to start"
                    RecState.Recording -> "● Recording — speak naturally"
                    RecState.Paused -> "Paused — tap Resume to carry on"
                },
                style = MaterialTheme.typography.labelMedium,
                color = when (s.rec) { RecState.Recording -> Vault.Error; RecState.Paused -> Vault.AmberText; else -> Vault.InkSecondary },
            )
            s.message?.let {
                Spacer(Modifier.height(12.dp))
                InfoNote(it, tone = NoteTone.Warning)
            }

            Spacer(Modifier.height(28.dp))
            // Controls: Discard · big Record/Stop · Pause/Resume
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                SmallControl(Icons.Outlined.Delete, "Discard", enabled = busy) { confirmDiscard = true }
                BigRecordButton(state = s.rec, onClick = { if (s.rec == RecState.Ready) vm.start() else vm.finish() })
                if (s.rec == RecState.Paused) SmallControl(Icons.Filled.PlayArrow, "Resume", enabled = true) { vm.resume() }
                else SmallControl(Icons.Filled.Pause, "Pause", enabled = s.rec == RecState.Recording) { vm.pause() }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (busy) "Tap the red square when you've finished" else "You can pause at any time",
                style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSpeakers) {
        SpeakerSheet(
            people = s.people, loading = s.peopleLoading, error = s.peopleError, selectedId = s.speaker?.id,
            onPick = { vm.setSpeaker(it); showSpeakers = false }, onDismiss = { showSpeakers = false },
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard this recording?",
            text = "What has been recorded so far will be deleted.",
            confirm = "Discard", onConfirm = { confirmDiscard = false; vm.discard() }, onDismiss = { confirmDiscard = false },
        )
    }
    if (confirmLeave) {
        ConfirmDialog(
            title = "Stop and leave?",
            text = "Tap \"Save it\" to keep this recording, or \"Discard\" to delete it.",
            confirm = "Discard", onConfirm = { confirmLeave = false; vm.discard(); onClose() }, onDismiss = { confirmLeave = false },
            secondary = "Save it", onSecondary = { confirmLeave = false; vm.finish() },
        )
    }
}

@Composable
private fun BigRecordButton(state: RecState, onClick: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val scale by pulse.animateFloat(1f, if (state == RecState.Recording) 1.12f else 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "scale")
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(128.dp)) {
        if (state == RecState.Recording) {
            Box(Modifier.size(112.dp).scale(scale).clip(CircleShape).background(Vault.Error.copy(alpha = 0.18f)))
        }
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Vault.Error,
            border = BorderStroke(4.dp, Color.White),
            shadowElevation = 6.dp,
            modifier = Modifier.size(104.dp).semantics {
                contentDescription = if (state == RecState.Ready) "Start recording" else "Finish recording"
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (state == RecState.Ready) Icon(Icons.Filled.Mic, null, tint = Color.White, modifier = Modifier.size(48.dp))
                else Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Color.White))
            }
        }
    }
}

@Composable
private fun SmallControl(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick, enabled = enabled, shape = CircleShape, color = Color.White,
            border = BorderStroke(1.dp, Vault.Border), shadowElevation = 1.dp, modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = if (enabled) Vault.Ink else Vault.Border, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (enabled) Vault.Ink else Vault.InkMuted)
    }
}

@Composable
private fun MicPermission(
    deniedForever: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(128.dp).clip(CircleShape).background(Vault.TealSoft).border(4.dp, Color.White, CircleShape))
            Box(Modifier.size(80.dp).clip(CircleShape).background(Vault.Teal), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Mic, null, tint = Color.White, modifier = Modifier.size(40.dp))
            }
            Box(
                Modifier.align(Alignment.BottomEnd).size(36.dp).clip(CircleShape).background(Vault.Terracotta),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Favorite, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "FIRST TIME RECORDING", style = MaterialTheme.typography.labelSmall, color = Vault.Teal,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Vault.TealSoft).padding(horizontal = 12.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text("Allow microphone access", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            if (deniedForever) "The microphone is turned off for Family Vault. Open Settings, tap Permissions, then Microphone, and choose Allow."
            else "Family Vault needs the microphone to record family stories in your own voice.",
            style = MaterialTheme.typography.bodyLarge, color = Vault.InkSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        // Honest privacy promise (recordings are private to the family; no "encrypted" claim).
        InfoNote(
            bold = "Private to your family.",
            text = "The microphone is only used while you're recording, and you choose who can listen.",
            icon = Icons.Outlined.Lock, tone = NoteTone.Success,
        )
        Spacer(Modifier.height(24.dp))
        if (deniedForever) PrimaryButton("Open Settings", onClick = onOpenSettings, icon = Icons.Outlined.Settings)
        else PrimaryButton("Allow Microphone", onClick = onAllow, icon = Icons.Filled.Mic)
        TextButton(onClick = onNotNow, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Not now", style = MaterialTheme.typography.labelLarge, color = Vault.InkSecondary)
        }
    }
}

/** Simple, large two- or three-button confirmation. */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = true,
    secondary: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Vault.Cream,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Row {
                if (secondary != null && onSecondary != null) {
                    TextButton(onClick = onSecondary, modifier = Modifier.height(48.dp)) {
                        Text(secondary, style = MaterialTheme.typography.labelLarge, color = Vault.Teal)
                    }
                }
                TextButton(onClick = onConfirm, modifier = Modifier.height(48.dp)) {
                    Text(confirm, style = MaterialTheme.typography.labelLarge, color = if (danger) Vault.Error else Vault.Teal)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge, color = Vault.InkSecondary)
            }
        },
    )
}
