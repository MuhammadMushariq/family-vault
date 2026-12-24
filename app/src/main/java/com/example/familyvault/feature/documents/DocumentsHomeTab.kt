package com.example.familyvault.feature.documents

import androidx.compose.runtime.LaunchedEffect

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familyvault.core.network.DocumentDto
import com.example.familyvault.data.DocumentCategory
import com.example.familyvault.data.DocumentRepository
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DocumentsHomeState(
    val recent: List<DocumentDto> = emptyList(),
    val counts: Map<String, Int> = emptyMap(),
    val total: Int = 0,
    val query: String = "",
    val results: List<DocumentDto> = emptyList(),
    val searching: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class DocumentsHomeViewModel @Inject constructor(private val docs: DocumentRepository) : ViewModel() {
    private val _state = MutableStateFlow(DocumentsHomeState())
    val state = _state.asStateFlow()
    private var searchJob: Job? = null

    init {
        refresh()
        viewModelScope.launch { docs.changes.collect { refresh(); if (_state.value.query.isNotBlank()) search() } }
    }

    fun refresh() = viewModelScope.launch {
        _state.update { it.copy(loading = it.recent.isEmpty() && it.total == 0, error = null) }
        docs.list(limit = 5)
            .onSuccess { r -> _state.update { it.copy(recent = r.items, counts = r.categoryCounts, total = r.total, loading = false) } }
            .onFailure { e -> _state.update { it.copy(error = e.message, loading = false) } }
    }

    fun onQuery(q: String) {
        _state.update { it.copy(query = q) }
        search(debounce = true)
    }

    private fun search(debounce: Boolean = false) {
        searchJob?.cancel()
        val q = _state.value.query
        if (q.isBlank()) { _state.update { it.copy(results = emptyList(), searching = false) }; return }
        _state.update { it.copy(searching = true) }
        searchJob = viewModelScope.launch {
            if (debounce) delay(300)
            docs.list(query = q)
                .onSuccess { r -> _state.update { it.copy(results = r.items) } }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(searching = false) }
        }
    }
}

/** Documents home: search, the category shelves, and recently added documents. */
@Composable
fun DocumentsHomeTab(
    header: @Composable () -> Unit,
    onOpenCategory: (DocumentCategory) -> Unit,
    onOpenDocument: (String) -> Unit,
    onUpload: () -> Unit,
    onHasContent: (Boolean) -> Unit = {},
    vm: DocumentsHomeViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val hasContent = s.total > 0
    LaunchedEffect(hasContent) { onHasContent(hasContent) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { header() }
        item {
            OutlinedTextField(
                value = s.query, onValueChange = vm::onQuery, singleLine = true,
                placeholder = { Text("Search by title or person", style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = Vault.InkSecondary) },
                trailingIcon = if (s.query.isNotEmpty()) {
                    { IconButton(onClick = { vm.onQuery("") }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Close, "Clear search", tint = Vault.InkSecondary) } }
                } else null,
                textStyle = MaterialTheme.typography.bodyLarge, shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border,
                    focusedContainerColor = Color.White, unfocusedContainerColor = Vault.Parchment,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }

        when {
            // ---- Search results
            s.query.isNotBlank() -> {
                if (s.searching && s.results.isEmpty()) item { Loading() }
                else if (s.results.isEmpty()) item {
                    MessageState("No documents found", "Nothing you can see matches \"${s.query.trim()}\".", icon = Icons.Filled.Search, modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
                } else {
                    item { SectionLabel("${s.results.size} found") }
                    items(s.results, key = { it.id }) { d -> Box(Modifier.padding(horizontal = 16.dp)) { DocumentRow(d, onClick = { onOpenDocument(d.id) }) } }
                }
            }
            s.loading -> item { Loading() }
            s.error != null && s.total == 0 -> item {
                MessageState("Couldn't load documents", s.error!!, icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = { vm.refresh() }, modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
            }
            s.total == 0 -> item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MessageState(
                        "Keep important papers safe",
                        "Birth certificates, nikahnamas, property deeds, degrees — upload a scan or take a photo, so the family never loses them.",
                        icon = Icons.Outlined.UploadFile, actionText = "Upload a Document", onAction = onUpload,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    )
                    PrivacyNote()
                }
            }
            else -> {
                // ---- Category shelves
                item { SectionLabel("Categories · ${s.total} ${if (s.total == 1) "document" else "documents"}") }
                val shelves = DocumentCategory.entries.filter { it != DocumentCategory.OTHER }.chunked(2)
                items(shelves.size) { i ->
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        shelves[i].forEach { c -> CategoryCard(c, s.counts[c.name] ?: 0, Modifier.weight(1f)) { onOpenCategory(c) } }
                        if (shelves[i].size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                item {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        CategoryCard(DocumentCategory.OTHER, s.counts[DocumentCategory.OTHER.name] ?: 0, Modifier.fillMaxWidth()) { onOpenCategory(DocumentCategory.OTHER) }
                    }
                }
                s.error?.let { item { InfoNote(it, tone = NoteTone.Error, modifier = Modifier.padding(horizontal = 16.dp)) } }

                // ---- Recently added
                item { SectionLabel("Recently added") }
                items(s.recent, key = { it.id }) { d -> Box(Modifier.padding(horizontal = 16.dp)) { DocumentRow(d, onClick = { onOpenDocument(d.id) }) } }
                item { Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { PrivacyNote() } }
            }
        }
    }
}

@Composable
private fun CategoryCard(c: DocumentCategory, count: Int, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), shadowElevation = 1.dp, modifier = modifier) {
        Row(Modifier.heightIn(min = 68.dp).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CategoryIcon(c, 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(c.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (count == 0) "Empty" else "$count ${if (count == 1) "file" else "files"}", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
            }
            Icon(Icons.Filled.ChevronRight, null, tint = Vault.InkMuted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp))
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
}

/** Honest wording: what the app actually does, without security claims it can't back up. */
@Composable
fun PrivacyNote(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Outlined.Lock, null, tint = Vault.Teal, modifier = Modifier.size(18.dp).padding(top = 2.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            "New documents are private to you unless you choose to share them. Family members only see documents shared with them.",
            style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
        )
    }
}
