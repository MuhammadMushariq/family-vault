package com.example.familyvault.feature.recipes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.RecipeDto
import com.example.familyvault.data.RecipeCategory
import com.example.familyvault.data.RecipeRepository
import com.example.familyvault.data.Visibility
import com.example.familyvault.data.formatMinutes
import com.example.familyvault.feature.memory.visibilityIcon
import com.example.familyvault.feature.stories.ConfirmDialog
import com.example.familyvault.navigation.RecipeDetailRoute
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RecipeDetailState(
    val recipe: RecipeDto? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val deleting: Boolean = false,
)

@HiltViewModel
class RecipeDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val recipes: RecipeRepository,
) : ViewModel() {
    val recipeId = savedState.toRoute<RecipeDetailRoute>().recipeId
    private val _state = MutableStateFlow(RecipeDetailState())
    val state = _state.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()
    private val _deleted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val deleted = _deleted.asSharedFlow()

    init {
        load()
        // Reload after this recipe is edited.
        viewModelScope.launch { recipes.changes.collect { if (!_state.value.deleting) load(quiet = true) } }
    }

    fun load(quiet: Boolean = false) = viewModelScope.launch {
        if (!quiet) _state.update { it.copy(loading = it.recipe == null, error = null) }
        recipes.get(recipeId)
            .onSuccess { r -> _state.update { it.copy(recipe = r, loading = false, error = null) } }
            .onFailure { e -> _state.update { it.copy(loading = false, error = if (it.recipe == null) e.message else null) } }
    }

    fun toggleSaved() {
        val r = _state.value.recipe ?: return
        _state.update { it.copy(recipe = r.copy(isSaved = !r.isSaved)) }
        viewModelScope.launch {
            recipes.setSaved(r.id, !r.isSaved)
                .onSuccess { saved -> _messages.emit(if (saved) "Saved to your recipes" else "Removed from your saved recipes") }
                .onFailure { e ->
                    _state.update { it.copy(recipe = it.recipe?.copy(isSaved = r.isSaved)) }
                    _messages.emit(e.message ?: "Couldn't update. Please try again.")
                }
        }
    }

    fun delete() {
        _state.update { it.copy(deleting = true) }
        viewModelScope.launch {
            recipes.delete(recipeId)
                .onSuccess { _deleted.emit(Unit) }
                .onFailure { e ->
                    _state.update { it.copy(deleting = false) }
                    _messages.emit(e.message ?: "Couldn't delete the recipe.")
                }
        }
    }
}

@Composable
fun RecipeDetailScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onStartCooking: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    vm: RecipeDetailViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { vm.deleted.collect { onBack() } }

    val r = s.recipe
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (r != null && r.steps.isNotEmpty()) {
                Box(Modifier.background(Vault.Cream).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    PrimaryButton("Start Cooking", onClick = { onStartCooking(r.id) }, icon = Icons.Filled.PlayArrow)
                }
            }
        },
        containerColor = Vault.Cream,
    ) { padding ->
        when {
            s.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            r == null -> Column(Modifier.fillMaxSize().statusBarsPadding()) {
                RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, Modifier.padding(16.dp), dark = false)
                MessageState(
                    "Couldn't open this recipe", s.error ?: "It may have been deleted, or it isn't shared with you.",
                    icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize(),
                )
            }
            else -> RecipeBody(
                r = r,
                modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
                onBack = onBack,
                onToggleSaved = vm::toggleSaved,
                onEdit = { onEdit(r.id) },
                onDelete = { confirmDelete = true },
                onOpenPerson = onOpenPerson,
            )
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete this recipe?",
            text = "\"${r?.title}\" will be removed for everyone in the family. This can't be undone.",
            confirm = "Delete",
            onConfirm = { confirmDelete = false; vm.delete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun RecipeBody(
    r: RecipeDto,
    modifier: Modifier,
    onBack: () -> Unit,
    onToggleSaved: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenPerson: (String) -> Unit,
) {
    var showSteps by rememberSaveable { mutableStateOf(false) }
    // Ticks are just for while you shop or cook; they're not saved.
    var ticked by rememberSaveable(r.id) { mutableStateOf(setOf<Int>()) }
    var menu by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // ---- Hero photo with floating buttons
        Box(Modifier.fillMaxWidth().height(280.dp)) {
            RecipePhoto(r.id, r.hasPhoto, r.updatedAt, RecipeCategory.from(r.category), Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.35f to Color.Transparent, 0.8f to Color.Transparent, 1f to Vault.Cream)))
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                Spacer(Modifier.weight(1f))
                RoundIconButton(
                    if (r.isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    if (r.isSaved) "Remove from saved" else "Save recipe", onToggleSaved,
                    tint = if (r.isSaved) Color(0xFFF0A07E) else Color.White,
                )
                // Only the person who added the recipe can change it (agreed rule).
                if (r.canEdit) {
                    Spacer(Modifier.width(8.dp))
                    Box {
                        RoundIconButton(Icons.Filled.MoreVert, "More options", { menu = true })
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Color.White) {
                            DropdownMenuItem(
                                text = { Text("Edit recipe", style = MaterialTheme.typography.bodyMedium) },
                                leadingIcon = { Icon(Icons.Outlined.Edit, null, tint = Vault.Teal) },
                                onClick = { menu = false; onEdit() }, modifier = Modifier.height(52.dp),
                            )
                            DropdownMenuItem(
                                text = { Text("Delete recipe", style = MaterialTheme.typography.bodyMedium, color = Vault.Error) },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = Vault.Error) },
                                onClick = { menu = false; onDelete() }, modifier = Modifier.height(52.dp),
                            )
                        }
                    }
                }
            }
        }

        Column(Modifier.offset(y = (-12).dp).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            RecipeCategory.from(r.category)?.let { c ->
                Text(c.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Vault.Terracotta)
            }
            Text(r.title, style = MaterialTheme.typography.headlineMedium)

            // ---- Whose recipe
            val c = r.contributor
            if (c != null) {
                Surface(onClick = { onOpenPerson(c.id) }, shape = RoundedCornerShape(18.dp), color = Vault.Parchment, border = BorderStroke(1.dp, Vault.Border)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        PersonAvatar(c.fullName, if (c.hasPhoto) ApiUrls.profilePhoto(c.id, c.updatedAt) else null, size = 44.dp, ring = Color.White)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${c.fullName}'s recipe", style = MaterialTheme.typography.titleSmall, color = Vault.Teal)
                            r.origin?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary) }
                        }
                        Icon(Icons.Filled.ChevronRight, "Open profile", tint = Vault.InkMuted)
                    }
                }
            } else if (r.origin != null) {
                Text(r.origin, style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary)
            }

            // ---- The story behind it
            r.description?.let {
                Text(
                    it, style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic), color = Vault.InkSecondary,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.75f))
                        .border(1.dp, Vault.BorderLight, RoundedCornerShape(14.dp)).padding(14.dp),
                )
            }

            // ---- Prep / Cook / Serves
            val facts = listOfNotNull(
                formatMinutes(r.prepMinutes)?.let { "Prep" to it },
                formatMinutes(r.cookMinutes)?.let { "Cook" to it },
                r.servings?.takeIf { it > 0 }?.let { "Serves" to if (it == 1) "1 person" else "$it people" },
            )
            if (facts.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    facts.forEach { (label, value) ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFAF3E8))
                                .border(1.dp, Vault.Border, RoundedCornerShape(14.dp)).padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted)
                            Text(value, style = MaterialTheme.typography.titleSmall, color = Vault.TealDark, textAlign = TextAlign.Center)
                        }
                    }
                }
            }

            // ---- Ingredients | Steps
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Vault.Container).padding(4.dp)) {
                SegmentButton("Ingredients (${r.ingredients.size})", !showSteps, Modifier.weight(1f)) { showSteps = false }
                SegmentButton("Steps (${r.steps.size})", showSteps, Modifier.weight(1f)) { showSteps = true }
            }
            if (!showSteps) {
                if (r.ingredients.isEmpty()) EmptyLine("No ingredients written down yet.")
                r.ingredients.forEachIndexed { i, ing ->
                    val on = i in ticked
                    Surface(
                        onClick = { ticked = if (on) ticked - i else ticked + i },
                        shape = RoundedCornerShape(14.dp), color = Color.White, border = BorderStroke(1.dp, Vault.BorderLight),
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = on, onCheckedChange = { ticked = if (on) ticked - i else ticked + i }, colors = CheckboxDefaults.colors(checkedColor = Vault.Teal))
                            Text(
                                buildAnnotatedString {
                                    ing.quantity?.takeIf { it.isNotBlank() }?.let { q -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Vault.TealDark)) { append(q) }; append("  ") }
                                    append(ing.item)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (on) Vault.InkMuted else Vault.Ink,
                                modifier = Modifier.padding(end = 8.dp, top = 8.dp, bottom = 8.dp),
                            )
                        }
                    }
                }
            } else {
                if (r.steps.isEmpty()) EmptyLine("No steps written down yet.")
                r.steps.forEachIndexed { i, step ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(Vault.TealSoft).border(1.dp, Vault.TealSoftBorder, CircleShape), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = Vault.Teal)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(step, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(top = 4.dp))
                    }
                }
            }

            // ---- Family notes & tips
            r.notes?.let { FamilyNotesCard(it) }

            // ---- Who added it and who can see it
            val vis = Visibility.fromApi(r.visibility)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(visibilityIcon(vis), null, tint = Vault.InkMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    listOfNotNull(r.addedBy?.let { if (r.isMine) "Added by you" else "Added by ${it.displayName}" }, vis.label).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun FamilyNotesCard(notes: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFF6E9))
            .border(2.dp, Color(0xFFE7BA88), RoundedCornerShape(18.dp)).padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Vault.Terracotta), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.FormatQuote, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("FAMILY NOTES & TIPS", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A3E16))
            Spacer(Modifier.height(4.dp))
            Text(notes, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF633318))
        }
    }
}

@Composable
private fun SegmentButton(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(10.dp),
        color = if (selected) Vault.Cream else Color.Transparent, shadowElevation = if (selected) 1.dp else 0.dp, modifier = modifier,
    ) {
        Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) Vault.TealDark else Vault.InkSecondary)
        }
    }
}

@Composable
private fun EmptyLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted)
}

@Composable
private fun RoundIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    dark: Boolean = true,
) {
    Surface(
        onClick = onClick, shape = CircleShape,
        color = if (dark) Color.Black.copy(alpha = 0.4f) else Color.White,
        border = if (dark) null else BorderStroke(1.dp, Vault.Border),
        modifier = modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, description, tint = if (dark) tint else Vault.Teal)
        }
    }
}
