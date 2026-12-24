package com.example.familyvault.feature.recipes

import androidx.compose.runtime.LaunchedEffect

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.SubcomposeAsyncImage
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.RecipeDto
import com.example.familyvault.data.RecipeCategory
import com.example.familyvault.data.RecipeFilter
import com.example.familyvault.data.RecipeRepository
import com.example.familyvault.data.formatMinutes
import com.example.familyvault.data.totalMinutes
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.NoteTone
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

data class RecipeBookState(
    val items: List<RecipeDto> = emptyList(),
    val counts: Map<String, Int> = emptyMap(),
    val savedCount: Int = 0,
    val filter: RecipeFilter = RecipeFilter.All,
    val query: String = "",
    val loading: Boolean = true,
    val error: String? = null,
    val actionError: String? = null,
) {
    val total: Int get() = counts.values.sum()
}

@HiltViewModel
class RecipeBookViewModel @Inject constructor(private val recipes: RecipeRepository) : ViewModel() {
    private val _state = MutableStateFlow(RecipeBookState())
    val state = _state.asStateFlow()
    private var job: Job? = null

    init {
        refresh()
        viewModelScope.launch { recipes.changes.collect { refresh() } }
    }

    fun setFilter(f: RecipeFilter) {
        _state.update { it.copy(filter = f) }
        refresh()
    }

    fun onQuery(q: String) {
        _state.update { it.copy(query = q) }
        refresh(debounce = true)
    }

    fun refresh(debounce: Boolean = false) {
        job?.cancel()
        _state.update { it.copy(loading = it.items.isEmpty(), error = null) }
        job = viewModelScope.launch {
            if (debounce) delay(300)
            val s = _state.value
            recipes.list(s.filter, s.query)
                .onSuccess { r -> _state.update { it.copy(items = r.items, counts = r.categoryCounts, savedCount = r.savedCount) } }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(loading = false) }
        }
    }

    fun toggleSaved(r: RecipeDto) = viewModelScope.launch {
        // Show the change straight away; the list refreshes after the server answers.
        _state.update { s -> s.copy(items = s.items.map { if (it.id == r.id) it.copy(isSaved = !r.isSaved) else it }, actionError = null) }
        recipes.setSaved(r.id, !r.isSaved).onFailure { e ->
            _state.update { s -> s.copy(items = s.items.map { if (it.id == r.id) it.copy(isSaved = r.isSaved) else it }, actionError = e.message) }
        }
    }
}

/** The family recipe book: search, shelves (categories and your saved ones) and a two-column grid. */
@Composable
fun RecipeBookTab(
    onOpenRecipe: (String) -> Unit,
    onAddRecipe: () -> Unit,
    header: @Composable () -> Unit,
    onHasContent: (Boolean) -> Unit = {},
    vm: RecipeBookViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val hasContent = s.total > 0 || s.items.isNotEmpty()
    LaunchedEffect(hasContent) { onHasContent(hasContent) }

    Column(Modifier.fillMaxSize()) {
        header()
        OutlinedTextField(
            value = s.query, onValueChange = vm::onQuery, singleLine = true,
            placeholder = { Text("Search recipes or ingredients", style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) },
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = Vault.InkSecondary) },
            trailingIcon = if (s.query.isNotEmpty()) {
                { androidx.compose.material3.IconButton(onClick = { vm.onQuery("") }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Close, "Clear search", tint = Vault.InkSecondary) } }
            } else null,
            textStyle = MaterialTheme.typography.bodyLarge, shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border,
                focusedContainerColor = Color.White, unfocusedContainerColor = Vault.Parchment,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )

        // Shelves. Only categories that have recipes are shown, so nobody taps into an empty shelf.
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { ShelfChip("All (${s.total})", s.filter == RecipeFilter.All) { vm.setFilter(RecipeFilter.All) } }
            item { ShelfChip("★ Saved (${s.savedCount})", s.filter == RecipeFilter.Saved) { vm.setFilter(RecipeFilter.Saved) } }
            items(RecipeCategory.entries.filter { (s.counts[it.name] ?: 0) > 0 || (s.filter as? RecipeFilter.Category)?.category == it }) { c ->
                ShelfChip("${c.label} (${s.counts[c.name] ?: 0})", (s.filter as? RecipeFilter.Category)?.category == c) {
                    vm.setFilter(RecipeFilter.Category(c))
                }
            }
        }
        s.actionError?.let { InfoNote(it, tone = NoteTone.Error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }

        when {
            s.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            s.error != null && s.items.isEmpty() -> MessageState(
                "Couldn't load recipes", s.error!!, icon = Icons.Outlined.CloudOff,
                actionText = "Try again", onAction = { vm.refresh() }, modifier = Modifier.fillMaxSize(),
            )
            s.items.isEmpty() -> when {
                s.query.isNotBlank() -> MessageState("No recipes found", "Nothing matches \"${s.query.trim()}\". Try a dish or an ingredient, like \"rice\".", icon = Icons.Filled.Search, modifier = Modifier.fillMaxSize())
                s.filter == RecipeFilter.Saved -> MessageState("No saved recipes yet", "Tap the bookmark on any recipe to keep it here. Only you see your saved list.", icon = Icons.Outlined.BookmarkBorder, modifier = Modifier.fillMaxSize())
                else -> MessageState(
                    "Start your family recipe book",
                    "Write down the dishes your family loves — Nani's biryani, Eid sweets, the Sunday paratha — before they're forgotten.",
                    icon = Icons.AutoMirrored.Outlined.MenuBook, actionText = "Add a Recipe", onAction = onAddRecipe, modifier = Modifier.fillMaxSize(),
                )
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(s.items, key = { it.id }) { r -> RecipeCard(r, onClick = { onOpenRecipe(r.id) }, onToggleSaved = { vm.toggleSaved(r) }) }
                item(span = { GridItemSpan(2) }) { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun ShelfChip(text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick,
        label = { Text(text, style = MaterialTheme.typography.labelMedium) },
        leadingIcon = if (selected) { { Icon(Icons.Filled.Check, null, modifier = Modifier.size(18.dp)) } } else null,
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Vault.Container, labelColor = Vault.InkSecondary,
            selectedContainerColor = Vault.Teal, selectedLabelColor = Color.White, selectedLeadingIconColor = Color.White,
        ),
        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = selected, borderColor = Vault.Border, selectedBorderColor = Vault.Teal),
        modifier = Modifier.heightIn(min = 44.dp),
    )
}

@Composable
private fun RecipeCard(r: RecipeDto, onClick: () -> Unit, onToggleSaved: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(18.dp), color = Color.White,
        border = BorderStroke(1.dp, Vault.Border), shadowElevation = 1.dp,
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1.25f)) {
                RecipePhoto(r.id, r.hasPhoto, r.updatedAt, RecipeCategory.from(r.category), Modifier.fillMaxSize())
                // 48dp touch target around a smaller visible circle
                Box(Modifier.align(Alignment.TopEnd).size(48.dp).padding(6.dp)) {
                    Surface(onClick = onToggleSaved, shape = CircleShape, color = Vault.Cream.copy(alpha = 0.92f), modifier = Modifier.fillMaxSize()) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (r.isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (r.isSaved) "Remove from saved" else "Save recipe",
                                tint = if (r.isSaved) Vault.Terracotta else Vault.InkSecondary, modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                RecipeCategory.from(r.category)?.let { c ->
                    Text(
                        c.label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(8.dp))
                            .background(Vault.TealDark.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Column(Modifier.padding(10.dp)) {
                Text(r.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val c = r.contributor
                    if (c != null) {
                        PersonAvatar(c.fullName, if (c.hasPhoto) ApiUrls.profilePhoto(c.id, c.updatedAt) else null, size = 22.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        c?.let { "by ${it.fullName}" } ?: "Added by ${r.addedBy?.displayName ?: "family"}",
                        style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                formatMinutes(r.totalMinutes())?.let { time ->
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Schedule, null, tint = Vault.Terracotta, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(time, style = MaterialTheme.typography.labelSmall, color = Vault.InkSecondary)
                    }
                }
            }
        }
    }
}

/** The dish photo, or a warm placeholder with a book icon when there's no photo. */
@Composable
fun RecipePhoto(recipeId: String, hasPhoto: Boolean, version: String, category: RecipeCategory?, modifier: Modifier = Modifier) {
    val placeholder: @Composable (Modifier) -> Unit = { m ->
        Box(m.background(Vault.Container), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.AutoMirrored.Outlined.MenuBook, null, tint = Vault.Terracotta.copy(alpha = 0.7f), modifier = Modifier.size(36.dp))
                category?.let { Text(it.label, style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted) }
            }
        }
    }
    if (!hasPhoto) { placeholder(modifier); return }
    SubcomposeAsyncImage(
        model = ApiUrls.recipePhoto(recipeId, version),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
        loading = { Box(Modifier.fillMaxSize().background(Vault.Container)) },
        error = { placeholder(Modifier.fillMaxSize()) },
    )
}
