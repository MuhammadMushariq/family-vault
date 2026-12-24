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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.SearchHitDto
import com.example.familyvault.core.network.SearchResultsDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.ActivityRepository
import com.example.familyvault.data.DocumentCategory
import com.example.familyvault.data.RecipeCategory
import com.example.familyvault.data.StoryCategory
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchState(val query: String = "", val results: SearchResultsDto? = null, val searching: Boolean = false, val error: String? = null)

@HiltViewModel
class SearchViewModel @Inject constructor(private val repo: ActivityRepository) : ViewModel() {
    private val _state = MutableStateFlow(SearchState())
    val state = _state.asStateFlow()
    private var job: Job? = null

    fun onQuery(q: String) {
        _state.update { it.copy(query = q, error = null) }
        job?.cancel()
        if (q.trim().length < 2) { _state.update { it.copy(results = null, searching = false) }; return }
        job = viewModelScope.launch {
            delay(350)
            _state.update { it.copy(searching = true) }
            repo.search(q)
                .onSuccess { r -> _state.update { it.copy(results = r) } }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(searching = false) }
        }
    }
}

/** One search box for the whole family archive. */
@Composable
fun SearchScreen(onBack: () -> Unit, onOpen: (ActivityTarget) -> Unit, vm: SearchViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(Modifier.fillMaxSize().background(Vault.Cream).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Vault.Teal) }
            OutlinedTextField(
                value = s.query, onValueChange = vm::onQuery, singleLine = true,
                placeholder = { Text("Search people, photos, stories…", style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = Vault.InkSecondary) },
                trailingIcon = if (s.query.isNotEmpty()) { { IconButton(onClick = { vm.onQuery("") }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Close, "Clear", tint = Vault.InkSecondary) } } } else null,
                textStyle = MaterialTheme.typography.bodyLarge, shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border, focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }
        val r = s.results
        when {
            s.query.trim().length < 2 -> MessageState(
                "Search the whole family archive",
                "Try a name (“Nani”), a place (“Lahore”), a dish (“biryani”) or a word from a story.",
                icon = Icons.Filled.Search, modifier = Modifier.fillMaxSize(),
            )
            s.searching && r == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            s.error != null && r == null -> MessageState("Search didn't work", s.error!!, modifier = Modifier.fillMaxSize())
            r != null && r.isEmpty -> MessageState("Nothing found", "Nothing you can see matches “${s.query.trim()}”.", icon = Icons.Filled.Search, modifier = Modifier.fillMaxSize())
            r != null -> LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                section("People", r.people) { h -> HitRow(h.title, h.subtitle, avatar = { PersonAvatar(h.title, if (h.hasPhoto) ApiUrls.profilePhoto(h.id, h.version.orEmpty()) else null, size = 44.dp) }) { onOpen(ActivityTarget.Person(h.id)) } }
                section("Photos", r.memories) { h -> HitRow(h.title, PartialDate.display(h.subtitle), avatar = { Thumb(ApiUrls.memoryImage(h.id)) }) { onOpen(ActivityTarget.Memory(h.id)) } }
                section("Voice stories", r.stories) { h -> HitRow(h.title, StoryCategory.from(h.subtitle)?.label, avatar = { IconTile(Icons.Outlined.Mic, Color(0xFF7A3E7B), Color(0xFFF3EBF4)) }) { onOpen(ActivityTarget.Story(h.id)) } }
                section("Recipes", r.recipes) { h ->
                    HitRow(h.title, RecipeCategory.from(h.subtitle)?.label, avatar = {
                        if (h.hasPhoto) Thumb(ApiUrls.recipePhoto(h.id, h.version.orEmpty())) else IconTile(Icons.AutoMirrored.Outlined.MenuBook, Vault.Terracotta, Color(0xFFFAF0E6))
                    }) { onOpen(ActivityTarget.Recipe(h.id)) }
                }
                section("Documents", r.documents) { h -> HitRow(h.title, DocumentCategory.from(h.subtitle).label, avatar = { IconTile(Icons.Outlined.FolderShared, Color(0xFF2C5282), Color(0xFFEBF0F5)) }) { onOpen(ActivityTarget.Document(h.id)) } }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(title: String, hits: List<SearchHitDto>, row: @Composable (SearchHitDto) -> Unit) {
    if (hits.isEmpty()) return
    item(key = "h-$title") {
        Text("${title.uppercase()} · ${hits.size}", style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted, modifier = Modifier.padding(start = 4.dp, top = 14.dp))
    }
    items(hits, key = { "$title-${it.id}" }) { row(it) }
}

@Composable
private fun HitRow(title: String, subtitle: String?, avatar: @Composable () -> Unit, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            avatar()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                subtitle?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 1) }
            }
            Icon(Icons.Filled.ChevronRight, null, tint = Vault.InkMuted)
        }
    }
}

@Composable
private fun Thumb(url: String) {
    AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Vault.Parchment))
}

@Composable
private fun IconTile(icon: ImageVector, tint: Color, bg: Color) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
}
