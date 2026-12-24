package com.example.familyvault.feature.documents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.familyvault.core.network.ContributorDto
import com.example.familyvault.core.network.DocumentDto
import com.example.familyvault.data.DocumentCategory
import com.example.familyvault.data.DocumentRepository
import com.example.familyvault.navigation.DocumentCategoryRoute
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CategoryState(
    val category: DocumentCategory,
    val items: List<DocumentDto> = emptyList(),
    val personFilter: String? = null,
    val loading: Boolean = true,
    val error: String? = null,
) {
    /** People who have documents on this shelf, for the filter chips. */
    val people: List<ContributorDto> get() = items.mapNotNull { it.person }.distinctBy { it.id }.sortedBy { it.fullName }
    val shown: List<DocumentDto> get() = personFilter?.let { id -> items.filter { it.person?.id == id } } ?: items
}

@HiltViewModel
class DocumentCategoryViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val docs: DocumentRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(CategoryState(DocumentCategory.from(savedState.toRoute<DocumentCategoryRoute>().category)))
    val state = _state.asStateFlow()

    init {
        refresh()
        viewModelScope.launch { docs.changes.collect { refresh() } }
    }

    fun refresh() = viewModelScope.launch {
        _state.update { it.copy(loading = it.items.isEmpty(), error = null) }
        docs.list(category = _state.value.category)
            .onSuccess { r -> _state.update { s -> s.copy(items = r.items, personFilter = s.personFilter?.takeIf { id -> r.items.any { it.person?.id == id } }) } }
            .onFailure { e -> _state.update { it.copy(error = e.message) } }
        _state.update { it.copy(loading = false) }
    }

    fun filter(personId: String?) = _state.update { it.copy(personFilter = personId) }
}

@Composable
fun DocumentCategoryScreen(
    onBack: () -> Unit,
    onOpenDocument: (String) -> Unit,
    onUpload: (DocumentCategory) -> Unit,
    vm: DocumentCategoryViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { VaultTopBar(s.category.label, onBack = onBack) },
        bottomBar = {
            Box(Modifier.background(Color.White).navigationBarsPadding().padding(16.dp)) {
                PrimaryButton("Add to ${s.category.label}", onClick = { onUpload(s.category) }, icon = Icons.Filled.Add)
            }
        },
        containerColor = Vault.Cream,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CategoryIcon(s.category, 36.dp)
                Text(
                    s.category.hint, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
            if (s.people.size > 1) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { PersonChip("Everyone (${s.items.size})", s.personFilter == null) { vm.filter(null) } }
                    items(s.people, key = { it.id }) { p ->
                        PersonChip("${p.fullName} (${s.items.count { it.person?.id == p.id }})", s.personFilter == p.id) { vm.filter(p.id) }
                    }
                }
            }
            when {
                s.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
                s.error != null && s.items.isEmpty() -> MessageState("Couldn't load documents", s.error!!, icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = { vm.refresh() }, modifier = Modifier.fillMaxSize())
                s.items.isEmpty() -> MessageState(
                    "Nothing in ${s.category.label} yet",
                    "${s.category.hint}. Add one with the button below — it stays private to you unless you choose to share it.",
                    icon = categoryStyle(s.category).icon, modifier = Modifier.fillMaxSize(),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(s.shown, key = { it.id }) { d -> DocumentRow(d, onClick = { onOpenDocument(d.id) }, showCategory = false) }
                }
            }
        }
    }
}

@Composable
private fun PersonChip(text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick,
        label = { Text(text, style = MaterialTheme.typography.labelMedium) },
        leadingIcon = if (selected) { { Icon(Icons.Filled.Check, null, modifier = Modifier.size(18.dp)) } } else null,
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.White, selectedContainerColor = Vault.Teal,
            selectedLabelColor = Color.White, selectedLeadingIconColor = Color.White,
        ),
        modifier = Modifier.heightIn(min = 44.dp),
    )
}
