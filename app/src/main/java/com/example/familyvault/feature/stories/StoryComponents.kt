package com.example.familyvault.feature.stories

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.ProfileDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.StoryCategory
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.theme.Vault

/** Each category gets its own soft colour so stories are easy to tell apart. */
fun categoryColors(c: StoryCategory?): Pair<Color, Color> = when (c) {
    StoryCategory.CHILDHOOD -> Color(0xFFFAECE6) to Color(0xFFB0472A)
    StoryCategory.FAMILY_HISTORY -> Color(0xFFE6F2EC) to Color(0xFF1E6B4E)
    StoryCategory.TRADITIONS -> Color(0xFFFFF4E0) to Color(0xFF8A5A0A)
    StoryCategory.ADVICE -> Color(0xFFF1EAF7) to Color(0xFF6A3D8F)
    StoryCategory.MARRIAGE -> Color(0xFFFCE8EE) to Color(0xFF9C2E52)
    StoryCategory.LIFE_EXPERIENCES -> Color(0xFFE6EEF7) to Color(0xFF2F5C8A)
    StoryCategory.HISTORICAL_EVENTS -> Color(0xFFEFEBE4) to Color(0xFF5A4E3E)
    StoryCategory.FUTURE_MESSAGES -> Color(0xFFE7F4F4) to Color(0xFF1D6A6A)
    null -> Vault.Parchment to Vault.InkSecondary
}

@Composable
fun CategoryPill(c: StoryCategory?, modifier: Modifier = Modifier) {
    if (c == null) return
    val (bg, fg) = categoryColors(c)
    Text(
        c.label.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        modifier = modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Waveform bars. [progress] 0–1 colours the played part; null = no playback (static). */
@Composable
fun WaveformBars(
    levels: List<Int>,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    played: Color = Vault.Teal,
    unplayed: Color = Vault.Border,
    head: Color = Vault.Terracotta,
    barWidth: Dp = 4.dp,
) {
    Canvas(modifier) {
        if (levels.isEmpty()) return@Canvas
        val bw = barWidth.toPx()
        val gap = ((size.width - bw * levels.size) / (levels.size - 1).coerceAtLeast(1)).coerceAtLeast(1f)
        val step = bw + gap
        val headIndex = progress?.let { (it * levels.size).toInt().coerceIn(0, levels.size - 1) }
        levels.forEachIndexed { i, level ->
            val h = (size.height * (0.12f + 0.88f * level / 100f)).coerceAtLeast(bw)
            val color = when {
                progress == null -> played
                i == headIndex -> head
                i < (headIndex ?: 0) -> played
                else -> unplayed
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(i * step, (size.height - h) / 2),
                size = Size(bw, h),
                cornerRadius = CornerRadius(bw / 2, bw / 2),
            )
        }
    }
}

/** Pick who is speaking (single choice), or "No one in particular". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeakerSheet(
    people: List<ProfileDto>,
    loading: Boolean,
    error: String?,
    selectedId: String?,
    onPick: (ProfileDto?) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Who is speaking?",
    subtitle: String = "The story will also appear on their profile.",
    noneLabel: String = "No one in particular",
    noneSubtitle: String = "Several people, or not in the tree yet",
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(people, query) { people.filter { it.fullName.contains(query.trim(), ignoreCase = true) } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Vault.Cream) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Search people by name…", style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) },
                    leadingIcon = { Icon(Icons.Filled.Search, null, tint = Vault.InkSecondary) },
                    textStyle = MaterialTheme.typography.bodyLarge, shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border,
                        focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
            }
            when {
                loading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
                error != null && people.isEmpty() -> InfoNote(error, tone = NoteTone.Error, modifier = Modifier.padding(20.dp))
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                    item {
                        SpeakerRow(name = noneLabel, subtitle = noneSubtitle, photo = null, selected = selectedId == null, isNone = true) {
                            onPick(null)
                        }
                    }
                    items(filtered, key = { it.id }) { p ->
                        SpeakerRow(
                            name = p.fullName,
                            subtitle = PartialDate.lifeSpan(p.birthDate, p.deathDate, p.isDeceased),
                            photo = if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null,
                            selected = p.id == selectedId,
                        ) { onPick(p) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SpeakerRow(name: String, subtitle: String?, photo: String?, selected: Boolean, isNone: Boolean = false, onClick: () -> Unit) {
    Surface(onClick = onClick, color = if (selected) Vault.TealSoft else Color.Transparent) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isNone) {
                Box(Modifier.size(48.dp).background(Vault.Parchment, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.PersonOff, null, tint = Vault.InkSecondary)
                }
            } else {
                PersonAvatar(name, photo, size = 48.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary) }
            }
            RadioButton(selected = selected, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = Vault.Teal))
        }
    }
}

/** Small "who is speaking" chip used on the record and save screens. */
@Composable
fun SpeakerChip(speaker: ProfileDto?, onChange: () -> Unit, enabled: Boolean = true) {
    Surface(
        onClick = onChange, enabled = enabled, shape = RoundedCornerShape(16.dp), color = Color.White,
        border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (speaker != null) PersonAvatar(speaker.fullName, if (speaker.hasPhoto) ApiUrls.profilePhoto(speaker.id, speaker.updatedAt) else null, size = 40.dp, ring = Vault.Teal)
            else Box(Modifier.size(40.dp).background(Vault.Parchment, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.PersonOff, null, tint = Vault.InkSecondary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Who is speaking?", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                Text(speaker?.fullName ?: "Choose a person (optional)", style = MaterialTheme.typography.titleSmall)
            }
            Text("Change", style = MaterialTheme.typography.labelMedium, color = Vault.Terracotta)
        }
    }
}
