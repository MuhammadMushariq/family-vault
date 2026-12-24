package com.example.familyvault.feature.memory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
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
import coil.compose.SubcomposeAsyncImage
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.MemoryDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.MemoryRepository
import com.example.familyvault.data.Visibility
import com.example.familyvault.feature.home.PhotoViewer
import com.example.familyvault.navigation.MemoryDetailRoute
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

// ------------------------------------------------------------------ State

data class MemoryDetailState(
    val memory: MemoryDto? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val deleting: Boolean = false,
    val downloading: Boolean = false,
)

sealed interface MemoryDetailEvent {
    data object Deleted : MemoryDetailEvent
    data class Message(val text: String) : MemoryDetailEvent
}

@HiltViewModel
class MemoryDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val memories: MemoryRepository,
) : ViewModel() {
    val memoryId: String = savedState.toRoute<MemoryDetailRoute>().memoryId
    private val _state = MutableStateFlow(MemoryDetailState())
    val state = _state.asStateFlow()
    private val _events = MutableSharedFlow<MemoryDetailEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    init {
        load()
        // Coming back from "Edit details" shows the new version.
        viewModelScope.launch { memories.changes.collect { if (!_state.value.deleting) load(quiet = true) } }
    }

    fun load(quiet: Boolean = false) = viewModelScope.launch {
        if (!quiet) _state.update { it.copy(loading = true, error = null) }
        memories.get(memoryId)
            .onSuccess { m -> _state.update { it.copy(memory = m, loading = false, error = null) } }
            .onFailure { e -> _state.update { if (quiet && it.memory != null) it.copy(loading = false) else it.copy(loading = false, error = e.message) } }
    }

    fun delete() {
        if (_state.value.deleting) return
        _state.update { it.copy(deleting = true) }
        viewModelScope.launch {
            memories.delete(memoryId)
                .onSuccess { _events.emit(MemoryDetailEvent.Deleted) }
                .onFailure { e ->
                    _state.update { it.copy(deleting = false) }
                    _events.emit(MemoryDetailEvent.Message(e.message ?: "Couldn't delete. Please try again."))
                }
        }
    }

    fun download() {
        val m = _state.value.memory ?: return
        if (_state.value.downloading) return
        _state.update { it.copy(downloading = true) }
        viewModelScope.launch {
            memories.saveToGallery(m)
                .onSuccess { _events.emit(MemoryDetailEvent.Message("Saved to your gallery (Pictures › Family Vault)")) }
                .onFailure { e -> _events.emit(MemoryDetailEvent.Message(e.message ?: "Couldn't save the photo.")) }
            _state.update { it.copy(downloading = false) }
        }
    }
}

// ------------------------------------------------------------------ Screen

@Composable
fun MemoryDetailScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    vm: MemoryDetailViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var fullScreen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                MemoryDetailEvent.Deleted -> onBack()
                is MemoryDetailEvent.Message -> snackbar.showSnackbar(e.text)
            }
        }
    }

    Scaffold(
        topBar = {
            VaultTopBar("Memory", onBack = onBack) {
                val m = s.memory
                if (m != null) {
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = Color.White) {
                            // Only the person who added a memory can change or delete it (agreed rule).
                            if (m.canEdit) {
                                MenuRow(Icons.Outlined.Edit, "Edit details", "Title, year, people & story") {
                                    menuOpen = false; onEdit(m.id)
                                }
                            }
                            MenuRow(Icons.Outlined.Download, "Download photo", "Save to your phone's gallery") {
                                menuOpen = false; vm.download()
                            }
                            if (m.canEdit) {
                                HorizontalDivider(color = Vault.BorderLight, modifier = Modifier.padding(horizontal = 8.dp))
                                MenuRow(Icons.Outlined.Delete, "Delete", "Removes it for everyone", danger = true) {
                                    menuOpen = false; confirmDelete = true
                                }
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = Vault.Cream,
    ) { padding ->
        val m = s.memory
        when {
            s.loading && m == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Vault.Teal)
            }
            m == null -> MessageState(
                title = "Couldn't open this memory",
                message = s.error ?: "It may have been deleted, or you no longer have access.",
                icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = { vm.load() },
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            else -> MemoryContent(
                m = m,
                downloading = s.downloading,
                onPhoto = { fullScreen = true },
                onOpenPerson = onOpenPerson,
                onTagPeople = { onEdit(m.id) },
                modifier = Modifier.padding(padding),
            )
        }
    }

    val m = s.memory
    if (fullScreen && m != null) PhotoViewer(m, onClose = { fullScreen = false })
    if (confirmDelete && m != null) DeleteMemoryDialog(m, deleting = s.deleting, onConfirm = vm::delete, onDismiss = { confirmDelete = false })
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, danger: Boolean = false, onClick: () -> Unit) {
    val fg = if (danger) Vault.Error else Vault.Ink
    DropdownMenuItem(
        text = {
            Column {
                Text(title, style = MaterialTheme.typography.labelMedium, color = fg)
                Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize), color = if (danger) Vault.Error.copy(alpha = 0.75f) else Vault.InkSecondary)
            }
        },
        leadingIcon = {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(if (danger) Vault.ErrorBg else Vault.TealSoft),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = if (danger) Vault.Error else Vault.Teal, modifier = Modifier.size(20.dp)) }
        },
        onClick = onClick,
        modifier = Modifier.heightIn(min = 60.dp).widthIn(min = 240.dp),
    )
}

@Composable
private fun MemoryContent(
    m: MemoryDto,
    downloading: Boolean,
    onPhoto: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onTagPeople: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Photo
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(Color(0xFF3B342C)).clickable(onClickLabel = "View full screen", onClick = onPhoto)) {
            SubcomposeAsyncImage(
                model = ApiUrls.memoryImage(m.id), contentDescription = m.title, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) } },
            )
            PartialDate.year(m.takenDate)?.let { year ->
                Text(
                    "$year", style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(12.dp).size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Fullscreen, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            if (downloading) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }

        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Column {
                Text(m.title, style = MaterialTheme.typography.headlineSmall)
                PartialDate.display(m.takenDate)?.let { date ->
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(Vault.Parchment), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.CalendarMonth, null, tint = Vault.Teal, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(date, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }

            m.description?.let {
                Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
                    Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().padding(16.dp))
                }
            }

            // People in this photo
            if (m.tagged.isNotEmpty() || m.canEdit) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("PEOPLE IN THIS PHOTO", style = MaterialTheme.typography.labelSmall, color = Vault.InkSecondary, modifier = Modifier.weight(1f))
                        if (m.tagged.isNotEmpty()) Text("Tap to open profile", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 8.dp)) {
                        items(m.tagged, key = { it.id }) { p ->
                            Column(
                                Modifier.width(80.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Open ${p.fullName}") { onOpenPerson(p.id) }.padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                PersonAvatar(p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id) else null, size = 64.dp, ring = Vault.Teal)
                                Spacer(Modifier.height(6.dp))
                                Text(p.fullName, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (m.canEdit) {
                            item {
                                Column(
                                    Modifier.width(80.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Tag people", onClick = onTagPeople).padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        Modifier.size(64.dp).clip(CircleShape).background(Color.White).border(2.dp, Vault.Border, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Filled.Add, null, tint = Vault.Teal) }
                                    Spacer(Modifier.height(6.dp))
                                    Text("Tag people", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Vault.Border)

            // Added by + visibility
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonAvatar(m.addedBy.displayName, null, size = 32.dp)
                Spacer(Modifier.width(10.dp))
                val added = formatAdded(m.createdAt)
                Text(
                    (if (m.isMine) "Added by you" else "Added by ${m.addedBy.displayName}") + (added?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
                )
            }
            val vis = Visibility.fromApi(m.visibility)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Vault.Parchment).border(1.dp, Vault.Border, RoundedCornerShape(14.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Vault.Teal), contentAlignment = Alignment.Center) {
                    Icon(
                        when (vis) { Visibility.FAMILY -> Icons.Outlined.Groups; Visibility.SELECTED -> Icons.Outlined.People; Visibility.ONLY_ME -> Icons.Outlined.Lock },
                        null, tint = Color.White, modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    when (vis) {
                        Visibility.FAMILY -> "Visible to the entire family"
                        Visibility.SELECTED -> if (m.isMine) "Visible to you and ${m.allowedUserIds.size} chosen ${if (m.allowedUserIds.size == 1) "person" else "people"}" else "Shared with selected people, including you"
                        Visibility.ONLY_ME -> "Only you can see this"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
            if (!m.canEdit) {
                Text(
                    "Only ${m.addedBy.displayName} can edit or delete this memory.",
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun formatAdded(iso: String): String? = runCatching {
    DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZoneId.systemDefault()).format(Instant.parse(iso))
}.getOrNull()

@Composable
private fun DeleteMemoryDialog(m: MemoryDto, deleting: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() },
        containerColor = Color.White,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Box(Modifier.size(64.dp).clip(CircleShape).background(Vault.ErrorBg), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Delete, null, tint = Vault.Error, modifier = Modifier.size(32.dp))
            }
        },
        title = { Text("Delete this memory?", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) },
        text = {
            Column {
                Text(
                    "This photo will be removed for everyone in the family.",
                    style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Vault.Cream).border(1.dp, Vault.Border, RoundedCornerShape(16.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = ApiUrls.memoryImage(m.id), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(m.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = listOfNotNull(
                            PartialDate.display(m.takenDate),
                            if (m.tagged.isNotEmpty()) "${m.tagged.size} tagged" else null,
                        ).joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                    }
                }
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Delete", onClick = onConfirm, loading = deleting, loadingText = "Deleting…", icon = Icons.Outlined.Delete, containerColor = Vault.Error)
                TextButton(onClick = onDismiss, enabled = !deleting, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = Vault.Ink)
                }
            }
        },
    )
}
