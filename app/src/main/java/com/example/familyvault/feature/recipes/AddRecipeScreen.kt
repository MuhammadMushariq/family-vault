package com.example.familyvault.feature.recipes

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil.compose.AsyncImage
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.IngredientDto
import com.example.familyvault.core.network.MemberDto
import com.example.familyvault.core.network.ProfileDto
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.data.ProfileRepository
import com.example.familyvault.data.RecipeCategory
import com.example.familyvault.data.RecipeInput
import com.example.familyvault.data.RecipeRepository
import com.example.familyvault.data.Visibility
import com.example.familyvault.feature.memory.VisibilitySheet
import com.example.familyvault.feature.memory.visibilityIcon
import com.example.familyvault.feature.stories.ConfirmDialog
import com.example.familyvault.feature.stories.SpeakerSheet
import com.example.familyvault.navigation.AddRecipeRoute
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ------------------------------------------------------------------ State

/** Editable rows keep a stable key so typing in one row never jumps to another. */
data class IngredientRow(val key: Long, val quantity: String = "", val item: String = "")
data class StepRow(val key: Long, val text: String = "")

data class AddRecipeState(
    val isEdit: Boolean = false,
    val loadingExisting: Boolean = false,
    val loadError: String? = null,
    val recipeId: String? = null,
    val photo: Uri? = null,
    val existingPhotoVersion: String? = null, // non-null when the saved recipe already has a photo
    val removePhoto: Boolean = false,
    val title: String = "",
    val contributor: ProfileDto? = null,
    val origin: String = "",
    val prep: String = "",
    val cook: String = "",
    val servings: String = "",
    val category: RecipeCategory? = null,
    val description: String = "",
    val ingredients: List<IngredientRow> = emptyList(),
    val steps: List<StepRow> = emptyList(),
    val notes: String = "",
    val visibility: Visibility = Visibility.FAMILY,
    val allowed: List<MemberDto> = emptyList(),
    val titleError: String? = null,
    val numberError: String? = null,
    val error: String? = null,
    val saving: Boolean = false,
    val progress: Float = 0f,
    val dirty: Boolean = false,
    // Pickers
    val people: List<ProfileDto> = emptyList(),
    val peopleLoading: Boolean = false,
    val members: List<MemberDto> = emptyList(),
    val membersLoading: Boolean = false,
    val pickerError: String? = null,
)

@HiltViewModel
class AddRecipeViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val recipes: RecipeRepository,
    private val profiles: ProfileRepository,
    private val families: FamilyRepository,
) : ViewModel() {
    private val route = savedState.toRoute<AddRecipeRoute>()
    private var nextKey = 0L
    private fun key() = nextKey++

    private val _state = MutableStateFlow(
        AddRecipeState(
            isEdit = route.recipeId != null,
            loadingExisting = route.recipeId != null,
            recipeId = route.recipeId,
            // Start with a few empty rows so it's obvious where to type.
            ingredients = List(3) { IngredientRow(key()) },
            steps = List(2) { StepRow(key()) },
        ),
    )
    val state = _state.asStateFlow()
    private val _done = MutableSharedFlow<String>(extraBufferCapacity = 1)
    /** Emits the saved recipe's id. */
    val done = _done.asSharedFlow()

    init {
        loadPeople()
        route.recipeId?.let(::loadExisting)
    }

    private fun loadPeople() = viewModelScope.launch {
        _state.update { it.copy(peopleLoading = true) }
        profiles.list()
            .onSuccess { list -> _state.update { s -> s.copy(people = list, contributor = s.contributor ?: list.firstOrNull { it.id == route.contributorId }) } }
            .onFailure { e -> _state.update { it.copy(pickerError = e.message) } }
        _state.update { it.copy(peopleLoading = false) }
    }

    fun retryLoad() { route.recipeId?.let(::loadExisting) }

    private fun loadExisting(id: String) = viewModelScope.launch {
        _state.update { it.copy(loadingExisting = true, loadError = null) }
        recipes.get(id)
            .onSuccess { r ->
                val allowed = if (r.visibility == Visibility.SELECTED.api && r.allowedUserIds.isNotEmpty()) {
                    families.members().getOrNull().orEmpty().filter { it.id in r.allowedUserIds }
                } else emptyList()
                _state.update {
                    it.copy(
                        loadingExisting = false,
                        existingPhotoVersion = if (r.hasPhoto) r.updatedAt else null,
                        title = r.title,
                        contributor = r.contributor?.let { c -> ProfileDto(id = c.id, familyId = r.familyId, fullName = c.fullName, hasPhoto = c.hasPhoto, updatedAt = c.updatedAt) },
                        origin = r.origin.orEmpty(),
                        prep = r.prepMinutes?.toString().orEmpty(),
                        cook = r.cookMinutes?.toString().orEmpty(),
                        servings = r.servings?.toString().orEmpty(),
                        category = RecipeCategory.from(r.category),
                        description = r.description.orEmpty(),
                        ingredients = r.ingredients.map { ing -> IngredientRow(key(), ing.quantity.orEmpty(), ing.item) } + IngredientRow(key()),
                        steps = r.steps.map { st -> StepRow(key(), st) }.ifEmpty { listOf(StepRow(key())) },
                        notes = r.notes.orEmpty(),
                        visibility = Visibility.fromApi(r.visibility),
                        allowed = allowed,
                        dirty = false,
                    )
                }
            }
            .onFailure { e -> _state.update { it.copy(loadingExisting = false, loadError = e.message) } }
    }

    fun loadMembers() {
        if (_state.value.members.isNotEmpty()) return
        _state.update { it.copy(membersLoading = true, pickerError = null) }
        viewModelScope.launch {
            families.members()
                .onSuccess { list -> _state.update { it.copy(members = list.filterNot { m -> m.isYou }) } }
                .onFailure { e -> _state.update { it.copy(pickerError = e.message) } }
            _state.update { it.copy(membersLoading = false) }
        }
    }

    private fun edit(f: (AddRecipeState) -> AddRecipeState) = _state.update { f(it).copy(dirty = true) }

    fun onPhoto(uri: Uri?) { if (uri != null) edit { it.copy(photo = uri, removePhoto = false) } }
    fun removePhoto() = edit { it.copy(photo = null, removePhoto = it.existingPhotoVersion != null) }
    fun onTitle(v: String) = edit { it.copy(title = v, titleError = null) }
    fun setContributor(p: ProfileDto?) = edit { it.copy(contributor = p) }
    fun onOrigin(v: String) = edit { it.copy(origin = v) }
    fun onPrep(v: String) = edit { it.copy(prep = v.filter(Char::isDigit).take(4), numberError = null) }
    fun onCook(v: String) = edit { it.copy(cook = v.filter(Char::isDigit).take(4), numberError = null) }
    fun onServings(v: String) = edit { it.copy(servings = v.filter(Char::isDigit).take(3), numberError = null) }
    fun toggleCategory(c: RecipeCategory) = edit { it.copy(category = if (it.category == c) null else c) }
    fun onDescription(v: String) = edit { it.copy(description = v) }
    fun onNotes(v: String) = edit { it.copy(notes = v) }
    fun setVisibility(v: Visibility, allowed: List<MemberDto>) = edit { it.copy(visibility = v, allowed = allowed) }

    fun onIngredient(key: Long, quantity: String? = null, item: String? = null) = edit { s ->
        s.copy(ingredients = s.ingredients.map { if (it.key == key) it.copy(quantity = quantity ?: it.quantity, item = item ?: it.item) else it })
    }
    fun addIngredient() = edit { it.copy(ingredients = it.ingredients + IngredientRow(key())) }
    fun removeIngredient(key: Long) = edit { s -> s.copy(ingredients = s.ingredients.filterNot { it.key == key }.ifEmpty { listOf(IngredientRow(key())) }) }

    fun onStep(key: Long, text: String) = edit { s -> s.copy(steps = s.steps.map { if (it.key == key) it.copy(text = text) else it }) }
    fun addStep() = edit { it.copy(steps = it.steps + StepRow(key())) }
    fun removeStep(key: Long) = edit { s -> s.copy(steps = s.steps.filterNot { it.key == key }.ifEmpty { listOf(StepRow(key())) }) }
    /** Up/down buttons instead of dragging: easier for shaky or older hands. */
    fun moveStep(key: Long, by: Int) = edit { s ->
        val i = s.steps.indexOfFirst { it.key == key }
        val j = i + by
        if (i < 0 || j !in s.steps.indices) s
        else s.copy(steps = s.steps.toMutableList().apply { add(j, removeAt(i)) })
    }

    fun save() {
        val s = _state.value
        if (s.saving) return
        val next = s.copy(
            titleError = if (s.title.isBlank()) "Please enter the recipe name, e.g. \"Nani's Chicken Karahi\"" else null,
            error = if (s.visibility == Visibility.SELECTED && s.allowed.isEmpty()) "Choose at least one person who can see this recipe." else null,
        )
        if (next.titleError != null || next.error != null) { _state.value = next; return }
        val input = RecipeInput(
            title = s.title, description = s.description, category = s.category, contributorProfileId = s.contributor?.id,
            origin = s.origin, prepMinutes = s.prep.toIntOrNull(), cookMinutes = s.cook.toIntOrNull(), servings = s.servings.toIntOrNull(),
            notes = s.notes,
            ingredients = s.ingredients.filter { it.item.isNotBlank() }.map { IngredientDto(it.quantity.ifBlank { null }, it.item) },
            steps = s.steps.map { it.text }.filter { it.isNotBlank() },
            visibility = s.visibility, allowedUserIds = s.allowed.map { it.id },
            photo = s.photo, removePhoto = s.removePhoto,
        )
        _state.value = next.copy(saving = true, progress = 0f)
        viewModelScope.launch {
            val onProgress: (Float) -> Unit = { p -> _state.update { it.copy(progress = p) } }
            val result = s.recipeId?.let { recipes.update(it, input, onProgress) } ?: recipes.create(input, onProgress)
            result
                .onSuccess { r -> _state.update { it.copy(dirty = false) }; _done.emit(r.id) }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(saving = false) }
        }
    }
}

// ------------------------------------------------------------------ Screen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddRecipeScreen(
    onSaved: (String) -> Unit,
    onClose: () -> Unit,
    vm: AddRecipeViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    var showPeople by remember { mutableStateOf(false) }
    var showVisibility by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPhoto(it) }
    val pickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    LaunchedEffect(Unit) { vm.done.collect(onSaved) }

    val tryClose: () -> Unit = {
        if (!s.saving) {
            if (s.dirty) confirmDiscard = true else onClose()
        }
    }
    BackHandler { tryClose() }

    Scaffold(
        topBar = { VaultTopBar(if (s.isEdit) "Edit recipe" else "Add recipe", onBack = tryClose, closeIcon = true, backEnabled = !s.saving) },
        bottomBar = {
            if (!s.loadingExisting && s.loadError == null) {
                Column(Modifier.background(Color.White).navigationBarsPadding().imePadding().padding(16.dp)) {
                    if (s.saving && s.photo != null) {
                        LinearProgressIndicator(
                            progress = { s.progress }, color = Vault.Teal, trackColor = Vault.Parchment,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    PrimaryButton(
                        if (s.isEdit) "Save Changes" else "Save Recipe",
                        onClick = vm::save, loading = s.saving, loadingText = "Saving…", icon = Icons.Filled.Check,
                    )
                }
            }
        },
        containerColor = Vault.Cream,
    ) { padding ->
        if (s.loadingExisting) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            return@Scaffold
        }
        s.loadError?.let {
            MessageState("Couldn't open this recipe", it, icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = vm::retryLoad, modifier = Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // ---- Photo
            PhotoPicker(s, onPick = pickPhoto, onRemove = vm::removePhoto, enabled = !s.saving)

            VaultTextField(
                value = s.title, onValueChange = vm::onTitle, label = "Recipe name", tag = FieldTag.Required,
                placeholder = "e.g. Nani's Chicken Karahi", error = s.titleError, enabled = !s.saving,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )

            // ---- Whose recipe
            Column {
                Text("Whose recipe is this?", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 6.dp))
                ContributorChip(s.contributor, onChange = { showPeople = true }, enabled = !s.saving)
                Text(
                    "Not in the family tree yet? Add them from the Tree tab first, then come back.",
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                )
            }

            VaultTextField(
                value = s.origin, onValueChange = vm::onOrigin, label = "Where it comes from", tag = FieldTag.Optional,
                placeholder = "e.g. Lahore, made every Eid since 1974", enabled = !s.saving,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            // ---- Times and servings
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField("Prep (min)", s.prep, vm::onPrep, Modifier.weight(1f), !s.saving)
                    NumberField("Cook (min)", s.cook, vm::onCook, Modifier.weight(1f), !s.saving)
                    NumberField("Serves", s.servings, vm::onServings, Modifier.weight(1f), !s.saving)
                }
                Text("All optional", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
            }

            // ---- Category
            Column {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text("Category", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Text("Optional", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal), color = Vault.InkMuted)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecipeCategory.entries.forEach { c ->
                        val on = s.category == c
                        FilterChip(
                            selected = on, onClick = { vm.toggleCategory(c) }, enabled = !s.saving,
                            label = { Text(c.label, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = if (on) { { Icon(Icons.Filled.Check, null, modifier = Modifier.size(18.dp)) } } else null,
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.White, selectedContainerColor = Vault.Teal,
                                selectedLabelColor = Color.White, selectedLeadingIconColor = Color.White,
                            ),
                            modifier = Modifier.heightIn(min = 44.dp),
                        )
                    }
                }
            }

            VaultTextField(
                value = s.description, onValueChange = vm::onDescription, label = "The story behind it", tag = FieldTag.Optional,
                placeholder = "When was it made? Who taught it? What makes it special?",
                singleLine = false, minLines = 3, enabled = !s.saving,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            // ---- Ingredients
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ingredients", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Text("Amount + item", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal), color = Vault.InkMuted)
                }
                s.ingredients.forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RowField(row.quantity, { vm.onIngredient(row.key, quantity = it) }, "1 kg", Modifier.width(104.dp), !s.saving, bold = true)
                        RowField(row.item, { vm.onIngredient(row.key, item = it) }, "Chicken", Modifier.weight(1f), !s.saving)
                        IconButton(onClick = { vm.removeIngredient(row.key) }, enabled = !s.saving, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Close, "Remove ingredient", tint = Vault.InkMuted)
                        }
                    }
                }
                AddRowButton("Add ingredient", enabled = !s.saving, onClick = vm::addIngredient)
            }

            // ---- Steps
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Steps", style = MaterialTheme.typography.labelMedium)
                Text(
                    "Write one step at a time. If a step has a time (\"simmer for 10 minutes\"), cooking mode offers a timer.",
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted,
                )
                s.steps.forEachIndexed { i, row ->
                    Surface(shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
                        Row(Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier.padding(top = 12.dp).size(30.dp).clip(CircleShape).background(Vault.Parchment).border(1.dp, Vault.Border, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = Vault.Teal) }
                            Spacer(Modifier.width(6.dp))
                            RowField(
                                row.text, { vm.onStep(row.key, it) }, if (i == 0) "e.g. Heat oil in the wok" else "What happens next?",
                                Modifier.weight(1f), !s.saving, singleLine = false, borderless = true,
                            )
                            Column {
                                IconButton(onClick = { vm.moveStep(row.key, -1) }, enabled = !s.saving && i > 0, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Filled.KeyboardArrowUp, "Move step ${i + 1} up", tint = if (i > 0) Vault.InkSecondary else Vault.Border)
                                }
                                IconButton(onClick = { vm.moveStep(row.key, 1) }, enabled = !s.saving && i < s.steps.lastIndex, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Filled.KeyboardArrowDown, "Move step ${i + 1} down", tint = if (i < s.steps.lastIndex) Vault.InkSecondary else Vault.Border)
                                }
                                IconButton(onClick = { vm.removeStep(row.key) }, enabled = !s.saving, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Outlined.DeleteOutline, "Remove step ${i + 1}", tint = Vault.InkMuted)
                                }
                            }
                        }
                    }
                }
                AddRowButton("Add step", enabled = !s.saving, onClick = vm::addStep)
            }

            VaultTextField(
                value = s.notes, onValueChange = vm::onNotes, label = "Family notes & tips", tag = FieldTag.Optional,
                placeholder = "e.g. Ammi always added the chillies at the very end",
                singleLine = false, minLines = 2, enabled = !s.saving,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            // ---- Who can see this
            Column {
                Text("Who can see this?", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 8.dp))
                Surface(
                    onClick = { showVisibility = true }, enabled = !s.saving,
                    shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Vault.TealSoft), contentAlignment = Alignment.Center) {
                            Icon(visibilityIcon(s.visibility), null, tint = Vault.Teal, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.visibility.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (s.visibility == Visibility.SELECTED) s.allowed.joinToString { it.displayName }.ifEmpty { "Tap to choose people" }
                                else s.visibility.explanation,
                                style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.Filled.KeyboardArrowDown, "Change", tint = Vault.InkMuted)
                    }
                }
                Text(
                    "Only you can edit or delete this recipe later.",
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                )
            }

            s.error?.let { InfoNote(it, tone = NoteTone.Error) }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showPeople) {
        SpeakerSheet(
            people = s.people, loading = s.peopleLoading, error = s.pickerError, selectedId = s.contributor?.id,
            onPick = { vm.setContributor(it); showPeople = false }, onDismiss = { showPeople = false },
            title = "Whose recipe is this?",
            subtitle = "The recipe will also appear on their profile.",
            noneLabel = "Not one person's",
            noneSubtitle = "A shared family recipe, or they're not in the tree yet",
        )
    }
    if (showVisibility) {
        VisibilitySheet(
            current = s.visibility, currentAllowed = s.allowed.map { it.id }.toSet(),
            members = s.members, membersLoading = s.membersLoading, error = s.pickerError,
            loadMembers = vm::loadMembers,
            onDone = { v, allowed -> vm.setVisibility(v, allowed); showVisibility = false },
            onDismiss = { showVisibility = false },
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = if (s.isEdit) "Discard your changes?" else "Discard this recipe?",
            text = if (s.isEdit) "Your changes haven't been saved." else "What you've typed hasn't been saved yet.",
            confirm = "Discard",
            onConfirm = { confirmDiscard = false; onClose() },
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun PhotoPicker(s: AddRecipeState, onPick: () -> Unit, onRemove: () -> Unit, enabled: Boolean) {
    val showing: Any? = s.photo ?: s.recipeId?.takeIf { s.existingPhotoVersion != null && !s.removePhoto }?.let { ApiUrls.recipePhoto(it, s.existingPhotoVersion.orEmpty()) }
    if (showing == null) {
        Surface(
            onClick = onPick, enabled = enabled, shape = RoundedCornerShape(18.dp), color = Vault.Parchment,
            border = BorderStroke(2.dp, Vault.Border), modifier = Modifier.fillMaxWidth().height(140.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(Vault.Container), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.AddAPhoto, null, tint = Vault.InkSecondary)
                }
                Spacer(Modifier.height(6.dp))
                Text("Add a photo of the dish", style = MaterialTheme.typography.labelMedium, color = Vault.Teal)
                Text("Or a photo of the handwritten recipe card", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, textAlign = TextAlign.Center)
            }
        }
    } else {
        Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(18.dp)).background(Vault.Container)) {
            AsyncImage(model = showing, contentDescription = "Recipe photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Row(Modifier.align(Alignment.BottomEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhotoButton("Change", enabled, onPick)
                PhotoButton("Remove", enabled, onRemove)
            }
        }
    }
}

@Composable
private fun PhotoButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.55f)) {
        Box(Modifier.heightIn(min = 44.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

@Composable
private fun ContributorChip(person: ProfileDto?, onChange: () -> Unit, enabled: Boolean) {
    Surface(onClick = onChange, enabled = enabled, shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (person != null) PersonAvatar(person.fullName, if (person.hasPhoto) ApiUrls.profilePhoto(person.id, person.updatedAt) else null, size = 40.dp, ring = Vault.Teal)
            else Box(Modifier.size(40.dp).background(Vault.Parchment, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.PersonOff, null, tint = Vault.InkSecondary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(person?.fullName ?: "Choose a person (optional)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(if (person == null) "Choose" else "Change", style = MaterialTheme.typography.labelMedium, color = Vault.Terracotta)
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier, enabled: Boolean) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Vault.InkSecondary, modifier = Modifier.padding(bottom = 4.dp))
        RowField(value, onChange, "–", Modifier.fillMaxWidth(), enabled, bold = true, number = true)
    }
}

@Composable
private fun RowField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier,
    enabled: Boolean,
    bold: Boolean = false,
    singleLine: Boolean = true,
    number: Boolean = false,
    borderless: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, enabled = enabled, singleLine = singleLine,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted, textAlign = if (number) TextAlign.Center else TextAlign.Start, modifier = Modifier.fillMaxWidth()) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            textAlign = if (number) TextAlign.Center else TextAlign.Start,
        ),
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number)
        else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = if (borderless) Color.Transparent else Vault.Teal,
            unfocusedBorderColor = if (borderless) Color.Transparent else Vault.Border,
            disabledBorderColor = if (borderless) Color.Transparent else Vault.BorderLight,
            focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, disabledContainerColor = Color.White,
            cursorColor = Vault.Teal,
        ),
        modifier = modifier.heightIn(min = 52.dp),
    )
}

@Composable
private fun AddRowButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(Icons.Filled.Add, null, tint = Vault.Teal, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = Vault.Teal)
    }
}
