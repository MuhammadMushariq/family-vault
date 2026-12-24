package com.example.familyvault.feature.people

import androidx.compose.runtime.LaunchedEffect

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GroupAdd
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.ProfileDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.MemoryRepository
import com.example.familyvault.data.ProfileRepository
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.components.Pill
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PeopleState(
    val query: String = "",
    val people: List<ProfileDto> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val totalInFamily: Int = 0,
)

@HiltViewModel
class PeopleViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    memories: MemoryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(PeopleState())
    val state = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        // Reload when people are added/edited, or new photos change the tag counts.
        viewModelScope.launch { merge(profiles.changes, memories.changes).collect { load(debounce = false) } }
    }

    fun onQuery(q: String) {
        _state.update { it.copy(query = q) }
        load(debounce = true)
    }

    fun load(debounce: Boolean = false) {
        job?.cancel()
        job = viewModelScope.launch {
            if (debounce) delay(300) // wait until the user stops typing
            val q = _state.value.query
            _state.update { it.copy(error = null) }
            profiles.list(q)
                .onSuccess { list ->
                    _state.update { it.copy(people = list, totalInFamily = if (q.isBlank()) list.size else it.totalInFamily) }
                }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(loading = false) }
        }
    }
}

@Composable
fun PeopleTab(familyName: String?, onOpenPerson: (String) -> Unit, onAddPerson: () -> Unit, onHasContent: (Boolean) -> Unit = {}, vm: PeopleViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val hasContent = state.totalInFamily > 0 || state.people.isNotEmpty()
    LaunchedEffect(hasContent) { onHasContent(hasContent) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
            Text("Family Members", style = MaterialTheme.typography.headlineSmall)
            val count = if (state.totalInFamily == 1) "1 person" else "${state.totalInFamily} people"
            Text(
                if (familyName != null) "$count in $familyName" else count,
                style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
            )
            Spacer(Modifier.size(12.dp))
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::onQuery,
                placeholder = { Text("Search people by name…", style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Vault.InkSecondary) },
                trailingIcon = if (state.query.isNotEmpty()) {
                    { IconButton(onClick = { vm.onQuery("") }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") } }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border,
                    focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            state.error != null && state.people.isEmpty() -> MessageState(
                title = "Couldn't load people", message = state.error!!, icon = Icons.Outlined.CloudOff,
                actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize(),
            )
            state.people.isEmpty() && state.query.isNotBlank() -> MessageState(
                title = "No one found", message = "No one called \"${state.query}\". Try a different name.",
                modifier = Modifier.fillMaxSize(),
            )
            state.people.isEmpty() -> MessageState(
                title = "No one added yet",
                message = "Add grandparents, parents and relatives — only a name is needed to start.",
                icon = Icons.Outlined.GroupAdd,
                actionText = "Add Person", onAction = onAddPerson,
                modifier = Modifier.fillMaxSize(),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.people, key = { it.id }) { p -> PersonRow(p, onClick = { onOpenPerson(p.id) }) }
            }
        }
    }
}

@Composable
private fun PersonRow(p: ProfileDto, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Vault.Border),
        modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PersonAvatar(p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null, size = 56.dp, ring = Vault.Parchment)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        p.fullName, style = MaterialTheme.typography.titleSmall.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (p.isDeceased) {
                        Spacer(Modifier.width(8.dp))
                        Pill("In memory")
                    }
                }
                PartialDate.lifeSpan(p.birthDate, p.deathDate, p.isDeceased)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize), color = Vault.InkSecondary)
                }
                val details = listOfNotNull(
                    p.birthplace,
                    when (p.taggedCount) { 0 -> null; 1 -> "1 photo"; else -> "${p.taggedCount} photos" },
                ).joinToString(" • ")
                if (details.isNotEmpty()) {
                    Text(details, style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Vault.InkMuted)
        }
    }
}
