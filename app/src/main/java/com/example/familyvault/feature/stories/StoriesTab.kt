package com.example.familyvault.feature.stories

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familyvault.core.audio.formatLength
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.RecordingDto
import com.example.familyvault.data.StoryCategory
import com.example.familyvault.data.StoryRepository
import com.example.familyvault.navigation.SaveStoryRoute
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PersonAvatar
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
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StoriesState(
    val items: List<RecordingDto> = emptyList(),
    val counts: Map<String, Int> = emptyMap(),
    val category: StoryCategory? = null,
    val query: String = "",
    val searching: Boolean = false,
    val nextCursor: String? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val importing: Boolean = false,
    val importError: String? = null,
)

@HiltViewModel
class StoriesViewModel @Inject constructor(private val stories: StoryRepository) : ViewModel() {
    private val _state = MutableStateFlow(StoriesState())
    val state = _state.asStateFlow()
    private val _imported = MutableSharedFlow<SaveStoryRoute>(extraBufferCapacity = 1)
    /** A file chosen from the phone is ready: open the save form for it. */
    val imported = _imported.asSharedFlow()
    private var job: Job? = null

    init {
        refresh(initial = true)
        viewModelScope.launch { stories.changes.collect { refresh() } }
    }

    fun setCategory(c: StoryCategory?) {
        _state.update { it.copy(category = c) }
        refresh(initial = true)
    }

    fun setSearching(on: Boolean) {
        _state.update { it.copy(searching = on, query = if (on) it.query else "") }
        if (!on) refresh(initial = true)
    }

    fun onQuery(q: String) {
        _state.update { it.copy(query = q) }
        refresh(initial = true, debounce = true)
    }

    fun refresh(initial: Boolean = false, debounce: Boolean = false) {
        job?.cancel()
        _state.update { it.copy(loading = initial && it.items.isEmpty(), refreshing = !initial, error = null) }
        job = viewModelScope.launch {
            if (debounce) delay(300)
            val s = _state.value
            stories.page(s.category, s.query, cursor = null)
                .onSuccess { p -> _state.update { it.copy(items = p.items, nextCursor = p.nextCursor, counts = p.categoryCounts ?: it.counts) } }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(loading = false, refreshing = false) }
        }
    }

    fun loadMore() {
        val s = _state.value
        val cursor = s.nextCursor ?: return
        if (s.loadingMore || s.loading || s.refreshing) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            stories.page(s.category, s.query, cursor)
                .onSuccess { p -> _state.update { st -> st.copy(items = (st.items + p.items).distinctBy { it.id }, nextCursor = p.nextCursor) } }
            _state.update { it.copy(loadingMore = false) }
        }
    }

    fun import(uri: android.net.Uri?) {
        if (uri == null) return
        _state.update { it.copy(importing = true, importError = null) }
        viewModelScope.launch {
            stories.importAudio(uri)
                .onSuccess { a -> _imported.emit(SaveStoryRoute(filePath = a.file.absolutePath, durationSec = a.durationSec)) }
                .onFailure { e -> _state.update { it.copy(importError = e.message) } }
            _state.update { it.copy(importing = false) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoriesTab(
    onOpenStory: (String) -> Unit,
    onRecord: () -> Unit,
    onImported: (SaveStoryRoute) -> Unit,
    onHasContent: (Boolean) -> Unit = {},
    vm: StoriesViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val hasContent = s.counts.values.sum() > 0 || s.items.isNotEmpty()
    LaunchedEffect(hasContent) { onHasContent(hasContent) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { vm.import(it) }
    LaunchedEffect(Unit) { vm.imported.collect(onImported) }

    val list = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 3 } }
    LaunchedEffect(nearEnd, s.items.size) { if (nearEnd) vm.loadMore() }

    Column(Modifier.fillMaxSize()) {
        // Header
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SPOKEN ARCHIVE", style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted)
                Text("Voice & Stories", style = MaterialTheme.typography.headlineSmall)
            }
            IconButton(onClick = { vm.setSearching(!s.searching) }, modifier = Modifier.size(48.dp)) {
                Icon(if (s.searching) Icons.Filled.Close else Icons.Filled.Search, if (s.searching) "Close search" else "Search stories", tint = Vault.Teal)
            }
        }
        if (s.searching) {
            OutlinedTextField(
                value = s.query, onValueChange = vm::onQuery, singleLine = true,
                placeholder = { Text("Search titles, notes or transcripts…", style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = Vault.InkSecondary) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                textStyle = MaterialTheme.typography.bodyLarge, shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border, focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        // Category chips (only categories that have stories, plus All)
        val total = s.counts.values.sum()
        val usedCategories = StoryCategory.entries.filter { (s.counts[it.name] ?: 0) > 0 }
        if (total > 0) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { CategoryChip("All ($total)", s.category == null) { vm.setCategory(null) } }
                items(usedCategories, key = { it.name }) { c -> CategoryChip("${c.label} (${s.counts[c.name]})", s.category == c) { vm.setCategory(c) } }
            }
        }

        s.importError?.let { InfoNote(it, tone = NoteTone.Error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }

        when {
            s.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            s.error != null && s.items.isEmpty() -> MessageState(
                "Couldn't load stories", s.error!!, icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = { vm.refresh(initial = true) },
                modifier = Modifier.fillMaxSize(),
            )
            s.items.isEmpty() && (s.query.isNotBlank() || s.category != null) -> MessageState(
                "No stories found", "Try another word or category.", modifier = Modifier.fillMaxSize(),
            )
            s.items.isEmpty() -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                MessageState(
                    title = "No stories yet",
                    message = "Record a grandparent telling a favourite story, a family recipe, or a message for the grandchildren.",
                    icon = Icons.Outlined.Mic, actionText = "Record a Story", onAction = onRecord,
                )
                UploadLink(importing = s.importing) { picker.launch("audio/*") }
            }
            else -> PullToRefreshBox(isRefreshing = s.refreshing, onRefresh = { vm.refresh() }, modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = list,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        // Gentle reminder of what this space is for
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                .background(Brush.horizontalGradient(listOf(Vault.TealSoft, Vault.Parchment))).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(Vault.Teal.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Mic, null, tint = Vault.Teal)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Family voices, kept for the grandchildren", style = MaterialTheme.typography.labelMedium, color = Vault.TealDark)
                                Text("Tap a story to listen together.", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                            }
                        }
                    }
                    items(s.items, key = { it.id }) { r -> StoryCard(r, onClick = { onOpenStory(r.id) }) }
                    item { UploadLink(importing = s.importing) { picker.launch("audio/*") } }
                    if (s.loadingMore) item {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal, modifier = Modifier.size(28.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.White, selectedContainerColor = Vault.Teal, selectedLabelColor = Color.White,
        ),
        modifier = Modifier.heightIn(min = 44.dp),
    )
}

/** For old voice notes or recordings made with another app. */
@Composable
private fun UploadLink(importing: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onClick, enabled = !importing, modifier = Modifier.heightIn(min = 48.dp)) {
            if (importing) CircularProgressIndicator(color = Vault.Teal, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            else Icon(Icons.Outlined.FileUpload, null, tint = Vault.Teal, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (importing) "Preparing the file…" else "Already have a recording? Upload it", style = MaterialTheme.typography.labelMedium, color = Vault.Teal)
        }
    }
}

@Composable
private fun StoryCard(r: RecordingDto, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(22.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            val sp = r.speaker
            PersonAvatar(
                sp?.fullName ?: r.addedBy.displayName,
                if (sp?.hasPhoto == true) ApiUrls.profilePhoto(sp.id, sp.updatedAt) else null,
                size = 56.dp, ring = Vault.Teal,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                CategoryPill(StoryCategory.from(r.category))
                if (r.category != null) Spacer(Modifier.height(4.dp))
                Text(r.title, fontFamily = Fraunces, style = MaterialTheme.typography.titleSmall.copy(fontFamily = Fraunces), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(sp?.fullName, formatLength(r.durationSec), if (r.visibility != "FAMILY") "🔒 private" else null).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(52.dp).clip(CircleShape).background(Vault.Teal), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${r.title}", tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }
    }
}
