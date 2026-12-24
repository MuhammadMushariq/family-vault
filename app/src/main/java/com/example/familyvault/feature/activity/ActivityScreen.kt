package com.example.familyvault.feature.activity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familyvault.core.network.ActivityItemDto
import com.example.familyvault.data.ActivityRepository
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class ActivityState(
    val items: List<ActivityItemDto> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ActivityViewModel @Inject constructor(private val repo: ActivityRepository) : ViewModel() {
    private val _state = MutableStateFlow(ActivityState())
    val state = _state.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true, error = null) }
        repo.page()
            .onSuccess { p ->
                _state.update { it.copy(items = p.items, loading = false, endReached = p.items.size < 40) }
                // Opening Activity counts as "seen": the badge on the More tab clears. Items keep their "New" mark for now.
                repo.markSeen()
            }
            .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
    }

    fun more() {
        val s = _state.value
        if (s.loadingMore || s.endReached || s.items.isEmpty()) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            repo.page(before = s.items.last().at)
                .onSuccess { p -> _state.update { it.copy(items = it.items + p.items.filterNot { n -> it.items.any { o -> o.type == n.type && o.targetId == n.targetId && o.at == n.at } }, endReached = p.items.size < 40) } }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(loadingMore = false) }
        }
    }
}

/** Where tapping an activity item goes. */
sealed interface ActivityTarget {
    data class Memory(val id: String) : ActivityTarget
    data class Story(val id: String) : ActivityTarget
    data class Recipe(val id: String) : ActivityTarget
    data class Document(val id: String) : ActivityTarget
    data class Person(val id: String) : ActivityTarget
    data object Members : ActivityTarget
}

private fun targetOf(i: ActivityItemDto): ActivityTarget = when (i.type) {
    "MEMORY_ADDED" -> ActivityTarget.Memory(i.targetId)
    "STORY_ADDED" -> ActivityTarget.Story(i.targetId)
    "RECIPE_ADDED" -> ActivityTarget.Recipe(i.targetId)
    "DOCUMENT_ADDED" -> ActivityTarget.Document(i.targetId)
    "MEMBER_JOINED" -> ActivityTarget.Members
    else -> ActivityTarget.Person(i.targetId)
}

private data class TypeStyle(val icon: ImageVector, val tint: Color, val bg: Color, val verb: String)

private fun styleOf(type: String) = when (type) {
    "MEMORY_ADDED" -> TypeStyle(Icons.Outlined.PhotoLibrary, Vault.Teal, Color(0xFFEBF3EF), "added a photo")
    "STORY_ADDED" -> TypeStyle(Icons.Outlined.Mic, Color(0xFF7A3E7B), Color(0xFFF3EBF4), "recorded a story")
    "RECIPE_ADDED" -> TypeStyle(Icons.AutoMirrored.Outlined.MenuBook, Vault.Terracotta, Color(0xFFFAF0E6), "added a recipe")
    "DOCUMENT_ADDED" -> TypeStyle(Icons.Outlined.FolderShared, Color(0xFF2C5282), Color(0xFFEBF0F5), "added a document")
    "PERSON_ADDED" -> TypeStyle(Icons.Outlined.PersonAdd, Color(0xFF1E663B), Color(0xFFEEF7F0), "added to the tree")
    "PERSON_EDITED" -> TypeStyle(Icons.Outlined.Edit, Vault.InkSecondary, Vault.Parchment, "updated")
    else -> TypeStyle(Icons.Outlined.WavingHand, Color(0xFF8A5600), Color(0xFFFFF8E6), "joined the family")
}

private val zone = ZoneId.systemDefault()
private fun localDay(iso: String): LocalDate = runCatching { Instant.parse(iso).atZone(zone).toLocalDate() }.getOrDefault(LocalDate.now())
private fun dayLabel(d: LocalDate): String {
    val today = LocalDate.now(zone)
    return when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "EEEE, d MMMM" else "d MMMM yyyy"))
    }
}
private fun time(iso: String) = runCatching { DateTimeFormatter.ofPattern("h:mm a").withZone(zone).format(Instant.parse(iso)) }.getOrDefault("")

@Composable
fun ActivityScreen(onBack: () -> Unit, onOpen: (ActivityTarget) -> Unit, vm: ActivityViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { VaultTopBar("Activity", onBack = onBack) }, containerColor = Vault.Cream) { padding ->
        when {
            s.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            s.error != null && s.items.isEmpty() -> MessageState("Couldn't load activity", s.error!!, icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize().padding(padding))
            s.items.isEmpty() -> MessageState("Nothing here yet", "When anyone adds a photo, story, recipe, document or person, it shows up here.", icon = Icons.Outlined.History, modifier = Modifier.fillMaxSize().padding(padding))
            else -> {
                val grouped = s.items.groupBy { localDay(it.at) }
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize().padding(padding),
                ) {
                    item {
                        Text(
                            "Shows what you're allowed to see. Private items from others never appear.",
                            style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    grouped.forEach { (day, items) ->
                        item(key = "day-$day") {
                            Text(dayLabel(day).uppercase(), style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted, modifier = Modifier.padding(start = 4.dp, top = 12.dp))
                        }
                        items(items, key = { "${it.type}-${it.targetId}-${it.at}" }) { i -> ActivityRow(i) { onOpen(targetOf(i)) } }
                    }
                    if (!s.endReached) item {
                        TextButton(onClick = vm::more, enabled = !s.loadingMore, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(if (s.loadingMore) "Loading…" else "Show older activity", style = MaterialTheme.typography.labelLarge, color = Vault.Teal)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityRow(i: ActivityItemDto, onClick: () -> Unit) {
    val st = styleOf(i.type)
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = if (i.isNew) Color(0xFFFFFBF5) else Color.White, border = BorderStroke(1.dp, if (i.isNew) Color(0xFFEFCFB6) else Vault.Border)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(st.bg), contentAlignment = Alignment.Center) { Icon(st.icon, null, tint = st.tint) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(i.actorName) }
                        append(" ")
                        append(st.verb)
                    },
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (i.type != "MEMBER_JOINED") Text(i.title, style = MaterialTheme.typography.labelMedium, color = Vault.TealDark, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(time(i.at), style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted)
            }
            if (i.isNew) {
                Text(
                    "NEW", style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Vault.Terracotta).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}
