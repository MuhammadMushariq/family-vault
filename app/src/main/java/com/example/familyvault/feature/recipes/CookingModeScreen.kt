package com.example.familyvault.feature.recipes

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TimerOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.familyvault.core.network.RecipeDto
import com.example.familyvault.data.RecipeRepository
import com.example.familyvault.navigation.CookingModeRoute
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.theme.Fraunces
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CookingState(
    val recipe: RecipeDto? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val step: Int = 0,
    val finished: Boolean = false,
    /** Total timer length and seconds left; null when no timer is running. */
    val timerTotalSec: Int? = null,
    val timerLeftSec: Int = 0,
    val timerStep: Int = 0,
    val timeUp: Boolean = false,
)

@HiltViewModel
class CookingModeViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val recipes: RecipeRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val route = savedState.toRoute<CookingModeRoute>()
    private val _state = MutableStateFlow(CookingState(step = route.startStep))
    val state = _state.asStateFlow()
    private var timerJob: Job? = null
    private var alarm: Ringtone? = null

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true, error = null) }
        recipes.get(route.recipeId)
            .onSuccess { r -> _state.update { it.copy(recipe = r, loading = false, step = it.step.coerceIn(0, (r.steps.size - 1).coerceAtLeast(0))) } }
            .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
    }

    fun next() = _state.update { s ->
        val last = (s.recipe?.steps?.size ?: 1) - 1
        if (s.step >= last) s.copy(finished = true) else s.copy(step = s.step + 1)
    }

    fun previous() = _state.update { s -> if (s.finished) s.copy(finished = false) else s.copy(step = (s.step - 1).coerceAtLeast(0)) }

    /** One timer at a time; it keeps counting when you move to another step. */
    fun startTimer(minutes: Int) {
        stopAlarm()
        timerJob?.cancel()
        val total = minutes * 60
        val endAt = SystemClock.elapsedRealtime() + total * 1000L
        _state.update { it.copy(timerTotalSec = total, timerLeftSec = total, timerStep = it.step, timeUp = false) }
        timerJob = viewModelScope.launch {
            while (isActive) {
                val left = ((endAt - SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceAtLeast(0)
                _state.update { it.copy(timerLeftSec = left) }
                if (left == 0) {
                    _state.update { it.copy(timeUp = true) }
                    playAlarm()
                    break
                }
                delay(250)
            }
        }
    }

    fun cancelTimer() {
        timerJob?.cancel()
        stopAlarm()
        _state.update { it.copy(timerTotalSec = null, timeUp = false) }
    }

    private fun playAlarm() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
        alarm = RingtoneManager.getRingtone(context, uri)?.apply {
            audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            isLooping = true
            play()
        }
        // Don't ring forever if nobody is in the kitchen.
        viewModelScope.launch { delay(60_000); stopAlarm() }
    }

    private fun stopAlarm() {
        alarm?.stop()
        alarm = null
    }

    override fun onCleared() {
        stopAlarm()
    }
}

/** Finds a time written in a step ("simmer for 10 minutes", "bake 1 hour") so the timer can be offered. */
fun suggestedMinutes(step: String): Int? {
    val m = Regex("""(\d{1,3})(?:\s*(?:-|–|to)\s*\d{1,3})?\s*(minutes?|mins?|hours?|hrs?)\b""", RegexOption.IGNORE_CASE).find(step) ?: return null
    val n = m.groupValues[1].toIntOrNull() ?: return null
    val minutes = if (m.groupValues[2].lowercase().startsWith("h")) n * 60 else n
    return minutes.takeIf { it in 1..600 }
}

private fun clock(sec: Int): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CookingModeScreen(onClose: () -> Unit, vm: CookingModeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var showIngredients by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var pickTimer by remember { mutableStateOf(false) }

    // The screen stays on while cooking, so nobody has to unlock the phone with messy hands.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { vm.cancelTimer(); onClose() }

    Column(Modifier.fillMaxSize().background(Color(0xFFFFFDF9)).statusBarsPadding().navigationBarsPadding()) {
        // ---- Header
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Vault.Teal))
            Spacer(Modifier.width(8.dp))
            Text("COOKING MODE", style = MaterialTheme.typography.labelSmall, color = Vault.Teal, modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.cancelTimer(); onClose() }, modifier = Modifier.size(48.dp).clip(CircleShape).background(Vault.Parchment)) {
                Icon(Icons.Filled.Close, "Close cooking mode", tint = Vault.Ink)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Vault.BorderLight))

        val r = s.recipe
        when {
            s.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            r == null -> MessageState("Couldn't open this recipe", s.error ?: "Please try again.", actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize())
            r.steps.isEmpty() -> MessageState("No steps yet", "This recipe doesn't have any steps written down.", actionText = "Close", onAction = onClose, modifier = Modifier.fillMaxSize())
            else -> {
                val total = r.steps.size
                // ---- Progress
                Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.title, style = MaterialTheme.typography.labelMedium, color = Vault.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Text(if (s.finished) "Done" else "Step ${s.step + 1} of $total", style = MaterialTheme.typography.titleSmall, color = Vault.Teal)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { if (s.finished) 1f else (s.step + 1f) / total }, color = Vault.Teal, trackColor = Vault.Border,
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
                    )
                }

                // ---- Running timer (stays visible on every step)
                s.timerTotalSec?.let { _ ->
                    TimerBanner(s, onCancel = vm::cancelTimer)
                }

                // ---- The step, in very large text
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    if (s.finished) {
                        Box(Modifier.size(64.dp).clip(CircleShape).background(Vault.TealSoft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Check, null, tint = Vault.Teal, modifier = Modifier.size(36.dp))
                        }
                        Spacer(Modifier.height(16.dp))
                        Text("All done!", fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = Vault.TealDark)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            r.contributor?.let { "Enjoy ${it.fullName}'s ${r.title}." } ?: "Enjoy your ${r.title}.",
                            style = MaterialTheme.typography.bodyLarge, color = Vault.InkSecondary, textAlign = TextAlign.Center,
                        )
                        r.notes?.let { Spacer(Modifier.height(20.dp)); FamilyNotesCard(it) }
                    } else {
                        Box(
                            Modifier.size(56.dp).clip(CircleShape).background(Vault.TealSoft).border(2.dp, Vault.Teal, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text("${s.step + 1}", fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Vault.Teal) }
                        Spacer(Modifier.height(20.dp))
                        val step = r.steps[s.step]
                        Text(step, fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 34.sp, color = Vault.TealDark, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(24.dp))

                        // Timer chip: offered when the step mentions a time; otherwise you can pick one.
                        if (s.timerTotalSec == null) {
                            val suggested = suggestedMinutes(step)
                            OutlinedButton(
                                onClick = { if (suggested != null) vm.startTimer(suggested) else pickTimer = true },
                                shape = RoundedCornerShape(50), border = BorderStroke(2.dp, Color(0xFFD9875A)),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFFAF0E4), contentColor = Color(0xFF9A461E)),
                                modifier = Modifier.heightIn(min = 52.dp),
                            ) {
                                Icon(Icons.Outlined.Timer, null, tint = Vault.Terracotta)
                                Spacer(Modifier.width(8.dp))
                                Text(if (suggested != null) "Start ${suggested} min timer" else "Set a timer", style = MaterialTheme.typography.labelLarge)
                            }
                            if (suggested != null) {
                                TextButton(onClick = { pickTimer = true }, modifier = Modifier.height(48.dp)) {
                                    Text("Choose a different time", style = MaterialTheme.typography.labelMedium, color = Vault.InkSecondary)
                                }
                            }
                        }
                    }
                }

                // ---- Bottom actions
                Column(Modifier.fillMaxWidth().background(Vault.Cream).padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (r.ingredients.isNotEmpty()) SmallAction(Icons.AutoMirrored.Outlined.FormatListBulleted, "Ingredients", Modifier.weight(1f)) { showIngredients = true }
                        if (r.notes != null) SmallAction(Icons.AutoMirrored.Outlined.StickyNote2, "Family notes", Modifier.weight(1f)) { showNotes = true }
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.LightMode, null, tint = Vault.Teal, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Screen stays on while cooking", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = vm::previous, enabled = s.step > 0 || s.finished,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Vault.Container, contentColor = Vault.Ink),
                            modifier = Modifier.weight(1f).height(56.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Previous", style = MaterialTheme.typography.labelLarge)
                        }
                        if (s.finished) {
                            PrimaryButton("Close", onClick = { vm.cancelTimer(); onClose() }, modifier = Modifier.weight(1f))
                        } else {
                            Button(
                                onClick = vm::next, shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Vault.Teal, contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(56.dp),
                            ) {
                                Text(if (s.step + 1 >= total) "Finish" else "Next", style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.width(6.dp))
                                Icon(if (s.step + 1 >= total) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward, null)
                            }
                        }
                    }
                }

                if (showIngredients) {
                    ModalBottomSheet(onDismissRequest = { showIngredients = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Vault.Cream) {
                        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
                            Text("Ingredients", style = MaterialTheme.typography.headlineSmall)
                            r.servings?.let { Text("Serves $it", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary) }
                            Spacer(Modifier.height(12.dp))
                            r.ingredients.forEach { ing ->
                                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(ing.quantity.orEmpty(), style = MaterialTheme.typography.titleSmall, color = Vault.TealDark, modifier = Modifier.width(96.dp))
                                    Text(ing.item, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                if (showNotes) {
                    AlertDialog(
                        onDismissRequest = { showNotes = false }, containerColor = Vault.Cream,
                        title = { Text("Family notes & tips", style = MaterialTheme.typography.titleLarge) },
                        text = { Text(r.notes.orEmpty(), style = MaterialTheme.typography.bodyLarge) },
                        confirmButton = { TextButton(onClick = { showNotes = false }, modifier = Modifier.height(48.dp)) { Text("Close", style = MaterialTheme.typography.labelLarge, color = Vault.Teal) } },
                    )
                }
            }
        }
    }

    if (pickTimer) {
        AlertDialog(
            onDismissRequest = { pickTimer = false }, containerColor = Vault.Cream,
            title = { Text("Set a timer", style = MaterialTheme.typography.titleLarge) },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 5, 10, 15, 20, 30, 45, 60, 90).forEach { m ->
                        Surface(
                            onClick = { pickTimer = false; vm.startTimer(m) }, shape = RoundedCornerShape(50),
                            color = Color.White, border = BorderStroke(1.dp, Vault.Border),
                        ) {
                            Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                Text(if (m < 60) "$m min" else if (m == 60) "1 hr" else "1 hr 30", style = MaterialTheme.typography.labelLarge, color = Vault.TealDark)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickTimer = false }, modifier = Modifier.height(48.dp)) { Text("Cancel", style = MaterialTheme.typography.labelLarge, color = Vault.InkSecondary) } },
        )
    }
}

@Composable
private fun TimerBanner(s: CookingState, onCancel: () -> Unit) {
    val bg = if (s.timeUp) Vault.Terracotta else Vault.TealSoft
    val fg = if (s.timeUp) Color.White else Vault.TealDark
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(18.dp)).background(bg).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Timer, null, tint = fg)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(if (s.timeUp) "Time's up!" else "Timer · step ${s.timerStep + 1}", style = MaterialTheme.typography.labelMedium, color = fg)
            if (!s.timeUp) Text(clock(s.timerLeftSec), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = fg)
        }
        TextButton(onClick = onCancel, modifier = Modifier.height(48.dp)) {
            Icon(if (s.timeUp) Icons.Filled.Check else Icons.Outlined.TimerOff, null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (s.timeUp) "Stop" else "Cancel", style = MaterialTheme.typography.labelLarge, color = fg)
        }
    }
}

@Composable
private fun SmallAction(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = modifier) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = Vault.Teal, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}
