package com.example.familyvault.feature.tree

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.ProfileDetailDto
import com.example.familyvault.core.network.ProfileDto
import com.example.familyvault.core.network.RelativeDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.PersonInput
import com.example.familyvault.data.ProfileRepository
import com.example.familyvault.data.Relation
import com.example.familyvault.feature.family.PhotoCircle
import com.example.familyvault.navigation.AddRelativeRoute
import com.example.familyvault.ui.components.FieldTag
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.VaultTextField
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ------------------------------------------------------------------ State

data class AddRelativeState(
    val loading: Boolean = true,
    val loadError: String? = null,
    val anchor: ProfileDetailDto? = null,
    val everyone: List<ProfileDto> = emptyList(),
    val useExisting: Boolean = false,
    // Choose existing
    val query: String = "",
    val existingId: String? = null,
    // Create new
    val photo: Uri? = null,
    val fullName: String = "",
    val birth: String = "",
    val deceased: Boolean = false,
    val death: String = "",
    // Child only: the other parent (null = not known / not in the tree)
    val otherParentId: String? = null,
    val nameError: String? = null,
    val birthError: String? = null,
    val deathError: String? = null,
    val error: String? = null,
    val saving: Boolean = false,
)

@HiltViewModel
class AddRelativeViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val profiles: ProfileRepository,
) : ViewModel() {
    private val route = savedState.toRoute<AddRelativeRoute>()
    val relation: Relation = Relation.valueOf(route.relation)
    private val _state = MutableStateFlow(AddRelativeState())
    val state = _state.asStateFlow()
    private val _done = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val done = _done.asSharedFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true, loadError = null) }
        val anchorJob = async { profiles.get(route.profileId) }
        val peopleJob = async { profiles.list() }
        val anchor = anchorJob.await()
        val people = peopleJob.await()
        val a = anchor.getOrNull()
        if (a == null) {
            _state.update { it.copy(loading = false, loadError = (anchor.exceptionOrNull() ?: people.exceptionOrNull())?.message) }
            return@launch
        }
        _state.update {
            it.copy(
                loading = false,
                anchor = a,
                everyone = people.getOrNull().orEmpty(),
                // A child usually belongs to the couple: preselect the husband/wife when there is exactly one.
                otherParentId = if (relation == Relation.CHILD) a.family.spouses.singleOrNull()?.id else null,
            )
        }
    }

    /** People who can be picked: not the person themselves and not already linked this way. */
    fun candidates(s: AddRelativeState): List<ProfileDto> {
        val a = s.anchor ?: return emptyList()
        val already = when (relation) {
            Relation.PARENT -> a.family.parents
            Relation.CHILD -> a.family.children
            Relation.SPOUSE -> a.family.spouses
            Relation.SIBLING -> a.family.siblings
        }.map { it.id }.toSet() + a.id
        val q = s.query.trim()
        return s.everyone.filter { it.id !in already && (q.isEmpty() || it.fullName.contains(q, ignoreCase = true)) }
    }

    fun setUseExisting(v: Boolean) = _state.update { it.copy(useExisting = v, error = null) }
    fun onQuery(v: String) = _state.update { it.copy(query = v) }
    fun pick(id: String) = _state.update { it.copy(existingId = id, error = null) }
    fun onPhoto(uri: Uri?) { if (uri != null) _state.update { it.copy(photo = uri) } }
    fun onName(v: String) = _state.update { it.copy(fullName = v, nameError = null) }
    fun onBirth(v: String) = _state.update { it.copy(birth = v, birthError = null) }
    fun onDeceased(v: Boolean) = _state.update { it.copy(deceased = v, deathError = null) }
    fun onDeath(v: String) = _state.update { it.copy(death = v, deathError = null) }
    fun onOtherParent(id: String?) = _state.update { it.copy(otherParentId = id) }

    fun save() {
        val s = _state.value
        val anchor = s.anchor ?: return
        if (s.saving) return
        var input: PersonInput? = null
        if (s.useExisting) {
            if (s.existingId == null) { _state.update { it.copy(error = "Choose someone from the list, or create a new person.") }; return }
        } else {
            val birth = PartialDate.parse(s.birth)
            val death = if (s.deceased) PartialDate.parse(s.death) else PartialDate.Parsed.Ok(null)
            val next = s.copy(
                nameError = if (s.fullName.isBlank()) "Please enter a full name" else null,
                birthError = (birth as? PartialDate.Parsed.Invalid)?.message,
                deathError = (death as? PartialDate.Parsed.Invalid)?.message,
            )
            if (next.nameError != null || next.birthError != null || next.deathError != null) { _state.value = next; return }
            input = PersonInput(
                fullName = s.fullName, gender = null,
                birthDate = (birth as PartialDate.Parsed.Ok).value,
                isDeceased = s.deceased, deathDate = (death as PartialDate.Parsed.Ok).value,
                birthplace = "", biography = "",
            )
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            profiles.addRelative(
                anchorId = anchor.id,
                relation = relation,
                existingId = if (s.useExisting) s.existingId else null,
                newPerson = input,
                photo = s.photo,
                otherParentId = if (relation == Relation.CHILD) s.otherParentId else null,
            )
                .onSuccess { _done.emit(Unit) }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(saving = false) }
        }
    }
}

// ------------------------------------------------------------------ Screen

private fun Relation.title() = when (this) {
    Relation.PARENT -> "parent"
    Relation.CHILD -> "child"
    Relation.SPOUSE -> "husband or wife"
    Relation.SIBLING -> "brother or sister"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddRelativeScreen(onDone: () -> Unit, vm: AddRelativeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPhoto(it) }
    LaunchedEffect(Unit) { vm.done.collect { onDone() } }
    val anchor = s.anchor

    Scaffold(
        topBar = {
            VaultTopBar(
                if (anchor != null) "Add ${vm.relation.title()} of ${anchor.fullName}" else "Add relative",
                onBack = onDone, backEnabled = !s.saving,
            )
        },
        bottomBar = {
            if (anchor != null) {
                Box(Modifier.background(Vault.Cream).navigationBarsPadding().imePadding().padding(16.dp)) {
                    PrimaryButton("Add to Tree", onClick = vm::save, loading = s.saving, loadingText = "Adding…", icon = Icons.Filled.Add)
                }
            }
        },
        containerColor = Vault.Cream,
    ) { padding ->
        when {
            s.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            anchor == null -> MessageState(
                "Couldn't load this person", s.loadError ?: "", icon = Icons.Outlined.CloudOff,
                actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize().padding(padding),
            )
            else -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Mode: existing person or new person
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeCard(
                        Icons.Outlined.Groups, "Choose existing", "Someone already in People",
                        selected = s.useExisting, modifier = Modifier.weight(1f),
                    ) { vm.setUseExisting(true) }
                    ModeCard(
                        Icons.Outlined.PersonAdd, "Create new person", "Quick details form",
                        selected = !s.useExisting, modifier = Modifier.weight(1f),
                    ) { vm.setUseExisting(false) }
                }

                if (s.useExisting) ExistingPicker(vm.candidates(s), s.query, s.existingId, vm::onQuery, vm::pick)
                else NewPersonForm(s, vm, onPickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })

                if (vm.relation == Relation.CHILD) OtherParentChooser(anchor, s.otherParentId, vm::onOtherParent)

                // Where they will appear
                val relativeName = if (s.useExisting) s.everyone.firstOrNull { it.id == s.existingId }?.fullName else s.fullName.trim().ifEmpty { null }
                InfoNote(
                    bold = "Tree placement:",
                    text = placementText(vm.relation, relativeName ?: "This person", anchor, s.otherParentId),
                    icon = Icons.Outlined.Info,
                    tone = NoteTone.Warning,
                )
                s.error?.let { InfoNote(it, tone = NoteTone.Error) }
            }
        }
    }
}

private fun placementText(relation: Relation, name: String, anchor: ProfileDetailDto, otherParentId: String?): String {
    val a = anchor.fullName
    return when (relation) {
        Relation.PARENT -> "$name will be shown one generation above $a, as their parent."
        Relation.SPOUSE -> "$name will be shown next to $a, as their husband or wife."
        Relation.CHILD -> {
            val other = anchor.family.spouses.firstOrNull { it.id == otherParentId }?.fullName
            if (other != null) "$name will be shown under $a and $other, as their child."
            else "$name will be shown under $a, as their child."
        }
        Relation.SIBLING -> {
            val parents = anchor.family.parents.joinToString(" and ") { it.fullName }
            "$name will be shown next to $a, sharing their parents ($parents)."
        }
    }
}

@Composable
private fun ModeCard(icon: ImageVector, title: String, subtitle: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) Vault.TealSoft else Color.White,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Vault.Teal else Vault.Border),
        modifier = modifier.heightIn(min = 96.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(if (selected) Vault.Teal else Vault.Parchment), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (selected) Color.White else Vault.InkSecondary, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.weight(1f))
                if (selected) Icon(Icons.Filled.CheckCircle, "Selected", tint = Vault.Teal, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.labelMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
        }
    }
}

@Composable
private fun ExistingPicker(
    people: List<ProfileDto>,
    query: String,
    selectedId: String?,
    onQuery: (String) -> Unit,
    onPick: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = query, onValueChange = onQuery, singleLine = true,
            placeholder = { Text("Search people by name…", style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) },
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = Vault.InkSecondary) },
            textStyle = MaterialTheme.typography.bodyLarge, shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border,
                focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (people.isEmpty()) {
            Text(
                if (query.isBlank()) "There's no one else to choose yet. Create a new person instead." else "No one matches \"$query\".",
                style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary,
            )
        }
        // A plain column (not a lazy list) because it sits inside the scrolling form.
        people.take(50).forEach { p ->
            val isOn = p.id == selectedId
            Surface(
                onClick = { onPick(p.id) },
                shape = RoundedCornerShape(16.dp),
                color = if (isOn) Vault.TealSoft else Color.White,
                border = BorderStroke(if (isOn) 2.dp else 1.dp, if (isOn) Vault.Teal else Vault.Border),
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PersonAvatar(p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.fullName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        PartialDate.lifeSpan(p.birthDate, p.deathDate, p.isDeceased)?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                        }
                    }
                    RadioButton(selected = isOn, onClick = { onPick(p.id) }, colors = RadioButtonDefaults.colors(selectedColor = Vault.Teal))
                }
            }
        }
    }
}

@Composable
private fun NewPersonForm(s: AddRelativeState, vm: AddRelativeViewModel, onPickPhoto: () -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PhotoCircle(
                uri = s.photo, label = "Add photo", caption = "Optional portrait or keepsake photo",
                onClick = onPickPhoto, enabled = !s.saving, size = 88.dp,
            )
            VaultTextField(
                value = s.fullName, onValueChange = vm::onName, label = "Full name", tag = FieldTag.Required,
                placeholder = "e.g. Zainab Khan", error = s.nameError, enabled = !s.saving,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )
            VaultTextField(
                value = s.birth, onValueChange = vm::onBirth, label = "Birth year or date", tag = FieldTag.Optional,
                placeholder = "e.g. 2016", error = s.birthError, enabled = !s.saving,
                helper = "Leave blank if unsure — anyone in the family can add it later.",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("This person has passed away", style = MaterialTheme.typography.labelMedium)
                    Text("Shows \"In memory\" on their profile", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                }
                Switch(checked = s.deceased, onCheckedChange = vm::onDeceased, enabled = !s.saving, colors = SwitchDefaults.colors(checkedTrackColor = Vault.Teal))
            }
            if (s.deceased) {
                VaultTextField(
                    value = s.death, onValueChange = vm::onDeath, label = "Date of passing", tag = FieldTag.Optional,
                    placeholder = "e.g. 2018", error = s.deathError, enabled = !s.saving,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OtherParentChooser(anchor: ProfileDetailDto, selectedId: String?, onSelect: (String?) -> Unit) {
    Column {
        Text("Other parent", style = MaterialTheme.typography.labelMedium)
        Text(
            if (anchor.family.spouses.isEmpty()) "Add ${anchor.fullName}'s husband or wife first if you want both parents shown."
            else "Who is the child's other parent?",
            style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            anchor.family.spouses.forEach { sp: RelativeDto ->
                FilterChip(
                    selected = selectedId == sp.id, onClick = { onSelect(sp.id) },
                    label = { Text(sp.fullName, style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = { PersonAvatar(sp.fullName, if (sp.hasPhoto) ApiUrls.profilePhoto(sp.id, sp.updatedAt) else null, size = 26.dp) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(containerColor = Color.White, selectedContainerColor = Vault.TealSoft),
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            FilterChip(
                selected = selectedId == null, onClick = { onSelect(null) },
                label = { Text("Not known / not in the tree", style = MaterialTheme.typography.labelMedium) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(containerColor = Color.White, selectedContainerColor = Vault.TealSoft),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}
