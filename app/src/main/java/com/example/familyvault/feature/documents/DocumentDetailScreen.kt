package com.example.familyvault.feature.documents

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil.compose.SubcomposeAsyncImage
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.DocumentDto
import com.example.familyvault.core.network.MemberDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.DocumentCategory
import com.example.familyvault.data.DocumentRepository
import com.example.familyvault.data.ExpiryDate
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.data.FileKind
import com.example.familyvault.data.PickedFile
import com.example.familyvault.data.Visibility
import com.example.familyvault.data.formatBytes
import com.example.familyvault.feature.memory.VisibilitySheet
import com.example.familyvault.feature.stories.ConfirmDialog
import com.example.familyvault.navigation.DocumentDetailRoute
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.SecondaryButton
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class DocumentDetailState(
    val doc: DocumentDto? = null,
    val loading: Boolean = true,
    val error: String? = null,
    // Preview of PDFs (downloaded into the app's private cache first)
    val previewFile: File? = null,
    val previewProgress: Float = 0f,
    val previewError: String? = null,
    val pageCount: Int? = null,
    // Actions
    val busy: String? = null, // e.g. "Opening…", "Saving…"
    val replacing: PickedFile? = null,
    val replaceProgress: Float? = null,
    val deleting: Boolean = false,
    val members: List<MemberDto> = emptyList(),
    val membersLoading: Boolean = false,
    val membersError: String? = null,
)

@HiltViewModel
class DocumentDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val docs: DocumentRepository,
    private val families: FamilyRepository,
) : ViewModel() {
    val documentId = savedState.toRoute<DocumentDetailRoute>().documentId
    private val _state = MutableStateFlow(DocumentDetailState())
    val state = _state.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()
    private val _open = MutableSharedFlow<Intent>(extraBufferCapacity = 1)
    val openIntents = _open.asSharedFlow()
    private val _deleted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val deleted = _deleted.asSharedFlow()

    init {
        load()
        viewModelScope.launch { docs.changes.collect { if (!_state.value.deleting) load(quiet = true) } }
    }

    fun load(quiet: Boolean = false) = viewModelScope.launch {
        if (!quiet) _state.update { it.copy(loading = it.doc == null, error = null) }
        docs.get(documentId)
            .onSuccess { d ->
                val versionChanged = _state.value.doc?.version != d.version
                _state.update { it.copy(doc = d, loading = false, error = null) }
                if (FileKind.of(d.mimeType) == FileKind.PDF && (versionChanged || _state.value.previewFile == null)) loadPdfPreview(d)
            }
            .onFailure { e -> _state.update { it.copy(loading = false, error = if (it.doc == null) e.message else null) } }
    }

    private fun loadPdfPreview(d: DocumentDto) = viewModelScope.launch {
        _state.update { it.copy(previewFile = null, previewError = null, previewProgress = 0f, pageCount = null) }
        docs.localFile(d) { p -> _state.update { it.copy(previewProgress = p) } }
            .onSuccess { f ->
                val pages = pdfPageCount(f)
                _state.update {
                    if (pages == null) it.copy(previewError = "This PDF can't be previewed here. Tap “Open” to view it in another app.")
                    else it.copy(previewFile = f, pageCount = pages)
                }
            }
            .onFailure { e -> _state.update { it.copy(previewError = e.message) } }
    }

    fun retryPreview() { _state.value.doc?.let(::loadPdfPreview) }

    /** Opens the file in another app on the phone (PDF reader, Word, Gallery…). */
    fun open(version: Int? = null) {
        val d = _state.value.doc ?: return
        val v = version ?: d.version
        val mime = d.versions.firstOrNull { it.version == v }?.mimeType ?: d.mimeType
        _state.update { it.copy(busy = "Opening…") }
        viewModelScope.launch {
            docs.localFile(d, v)
                .onSuccess { f -> _open.emit(docs.openIntent(f, mime)) }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't open the document.") }
            _state.update { it.copy(busy = null) }
        }
    }

    fun saveToDownloads(version: Int? = null) {
        val d = _state.value.doc ?: return
        _state.update { it.copy(busy = "Saving…") }
        viewModelScope.launch {
            docs.saveToDownloads(d, version ?: d.version)
                .onSuccess { name -> _messages.emit("Saved “$name” to Downloads › Family Vault") }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't save the document.") }
            _state.update { it.copy(busy = null) }
        }
    }

    fun onReplacementPicked(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            docs.describe(uri)
                .onSuccess { f -> _state.update { it.copy(replacing = f) } }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't use that file.") }
        }
    }

    fun cancelReplace() = _state.update { it.copy(replacing = null) }

    fun confirmReplace() {
        val f = _state.value.replacing ?: return
        _state.update { it.copy(replaceProgress = 0f) }
        viewModelScope.launch {
            docs.replaceFile(documentId, f) { p -> _state.update { it.copy(replaceProgress = p) } }
                .onSuccess { d -> _state.update { it.copy(doc = d) }; _messages.emit("New version uploaded. The earlier file is kept under “Earlier versions”.") }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't upload the new version.") }
            _state.update { it.copy(replacing = null, replaceProgress = null) }
        }
    }

    fun loadMembers() {
        if (_state.value.members.isNotEmpty()) return
        _state.update { it.copy(membersLoading = true, membersError = null) }
        viewModelScope.launch {
            families.members()
                .onSuccess { list -> _state.update { it.copy(members = list.filterNot { m -> m.isYou }) } }
                .onFailure { e -> _state.update { it.copy(membersError = e.message) } }
            _state.update { it.copy(membersLoading = false) }
        }
    }

    fun setVisibility(v: Visibility, allowed: List<MemberDto>) = viewModelScope.launch {
        if (v == Visibility.SELECTED && allowed.isEmpty()) { _messages.emit("Choose at least one person who can see this document."); return@launch }
        docs.setVisibility(documentId, v, allowed.map { it.id })
            .onSuccess { d -> _state.update { it.copy(doc = d) }; _messages.emit("Now visible to: ${v.label.lowercase()}") }
            .onFailure { e -> _messages.emit(e.message ?: "Couldn't change who can see it.") }
    }

    fun delete() {
        _state.update { it.copy(deleting = true) }
        viewModelScope.launch {
            docs.delete(documentId)
                .onSuccess { _deleted.emit(Unit) }
                .onFailure { e -> _state.update { it.copy(deleting = false) }; _messages.emit(e.message ?: "Couldn't delete the document.") }
        }
    }
}

private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy")
private fun isoDay(iso: String) = runCatching { OffsetDateTime.parse(iso).format(dateFmt) }.getOrDefault("")

@Composable
fun DocumentDetailScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    onViewFull: (String, Int?) -> Unit,
    vm: DocumentDetailViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showVisibility by remember { mutableStateOf(false) }
    var showVersions by remember { mutableStateOf(false) }
    val pickReplacement = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.onReplacementPicked(it) }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { vm.deleted.collect { onBack() } }
    LaunchedEffect(Unit) {
        vm.openIntents.collect { intent ->
            try { context.startActivity(Intent.createChooser(intent, "Open with")) }
            catch (_: ActivityNotFoundException) { snackbar.showSnackbar("No app on this phone can open this type of file. Try “Save to Downloads”.") }
        }
    }

    val d = s.doc
    Scaffold(
        topBar = {
            VaultTopBar("Document", onBack = onBack, actions = {
                if (d?.canEdit == true) {
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.MoreVert, "More options", tint = Vault.Teal) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Color.White) {
                            DropdownMenuItem(
                                text = { Text("Edit details", style = MaterialTheme.typography.bodyMedium) },
                                leadingIcon = { Icon(Icons.Outlined.Edit, null, tint = Vault.Teal) },
                                onClick = { menu = false; onEdit(d.id) }, modifier = Modifier.height(52.dp),
                            )
                            DropdownMenuItem(
                                text = { Text("Delete document", style = MaterialTheme.typography.bodyMedium, color = Vault.Error) },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = Vault.Error) },
                                onClick = { menu = false; confirmDelete = true }, modifier = Modifier.height(52.dp),
                            )
                        }
                    }
                }
            })
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (d != null) {
                Column(Modifier.background(Color.White).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    s.busy?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Open", onClick = { vm.open() }, icon = Icons.AutoMirrored.Filled.OpenInNew, enabled = s.busy == null, modifier = Modifier.weight(1f))
                        SecondaryButton("Download", onClick = { vm.saveToDownloads() }, icon = Icons.Outlined.Download, enabled = s.busy == null, modifier = Modifier.weight(1f))
                    }
                    if (d.canEdit) {
                        TextButton(onClick = { pickReplacement.launch(DOCUMENT_MIME_TYPES) }, enabled = s.replaceProgress == null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Icon(Icons.Outlined.SwapHoriz, null, tint = Vault.Teal)
                            Spacer(Modifier.width(8.dp))
                            Text("Replace with a new version", style = MaterialTheme.typography.labelLarge, color = Vault.Teal)
                        }
                    }
                }
            }
        },
        containerColor = Vault.Cream,
    ) { padding ->
        when {
            s.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            d == null -> MessageState(
                "Couldn't open this document", s.error ?: "It may have been deleted, or it isn't shared with you.",
                icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize().padding(padding),
            )
            else -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Preview(d, s, onViewFull = { onViewFull(d.id, null) }, onRetry = vm::retryPreview)

                Column {
                    Text(d.title, style = MaterialTheme.typography.headlineSmall, color = Vault.TealDark)
                    d.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary, modifier = Modifier.padding(top = 6.dp)) }
                }

                // ---- Who can see it
                val vis = Visibility.fromApi(d.visibility)
                val st = visibilityStyle(vis)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(st.background).border(1.dp, st.border, RoundedCornerShape(16.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(st.text), contentAlignment = Alignment.Center) {
                        Icon(visibilityIconFor(vis), null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(vis.label, style = MaterialTheme.typography.titleSmall, color = st.text)
                        Text(
                            when (vis) {
                                Visibility.ONLY_ME -> if (d.isMine) "Only you can see this document." else "Shared with you."
                                Visibility.SELECTED -> if (d.isMine) "You and ${d.sharedWithCount ?: 0} ${if (d.sharedWithCount == 1) "person" else "people"} you chose." else "Shared with you and a few others."
                                Visibility.FAMILY -> "Everyone in the family can see it."
                            },
                            style = MaterialTheme.typography.bodySmall, color = st.text,
                        )
                    }
                    if (d.canEdit) {
                        Surface(onClick = { showVisibility = true }, shape = RoundedCornerShape(12.dp), color = Color.White, border = BorderStroke(1.dp, st.border)) {
                            Box(Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                Text("Change", style = MaterialTheme.typography.labelMedium, color = st.text)
                            }
                        }
                    }
                }

                // ---- Details
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Vault.Border, RoundedCornerShape(16.dp))) {
                    val cat = DocumentCategory.from(d.category)
                    InfoRow("Category") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(categoryStyle(cat).icon, null, tint = categoryStyle(cat).tint, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(cat.label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    d.person?.let { p ->
                        Divider()
                        Surface(onClick = { onOpenPerson(p.id) }, color = Color.Transparent) {
                            InfoRow("About") {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PersonAvatar(p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null, size = 28.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(p.fullName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Icon(Icons.Filled.ChevronRight, null, tint = Vault.InkMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    PartialDate.display(d.documentDate)?.let { Divider(); InfoRow("Document date") { Value(it) } }
                    ExpiryDate.display(d.expiryDate)?.let { exp ->
                        Divider()
                        InfoRow("Expires") {
                            Column(horizontalAlignment = Alignment.End) {
                                Value(exp)
                                ExpiryBadge(d.expiryDate)
                            }
                        }
                    }
                    Divider()
                    InfoRow("File") { Value("${FileKind.of(d.mimeType).badge} · ${formatBytes(d.sizeBytes)}${s.pageCount?.let { " · $it page${if (it == 1) "" else "s"}" } ?: ""}") }
                    Divider()
                    InfoRow("Uploaded by") { Value("${if (d.isMine) "You" else d.addedBy?.displayName ?: "Family member"} · ${isoDay(d.createdAt)}") }

                    // ---- Versions
                    if (d.versions.size > 1) {
                        Divider()
                        Surface(onClick = { showVersions = !showVersions }, color = Vault.Parchment.copy(alpha = 0.5f)) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Version ${d.version}", style = MaterialTheme.typography.labelMedium, color = Vault.Teal, modifier = Modifier.weight(1f))
                                Text("Earlier versions (${d.versions.size - 1})", style = MaterialTheme.typography.labelMedium, color = Vault.Teal)
                                Icon(if (showVersions) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = Vault.Teal)
                            }
                        }
                        if (showVersions) {
                            d.versions.filter { it.version != d.version }.forEach { v ->
                                Divider()
                                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Version ${v.version}", style = MaterialTheme.typography.labelMedium)
                                        Text("${FileKind.of(v.mimeType).badge} · ${formatBytes(v.sizeBytes)} · ${v.uploadedBy} · ${isoDay(v.createdAt)}", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                                    }
                                    IconButton(onClick = { vm.open(v.version) }, enabled = s.busy == null, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open version ${v.version}", tint = Vault.Teal)
                                    }
                                    IconButton(onClick = { vm.saveToDownloads(v.version) }, enabled = s.busy == null, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Outlined.Download, "Save version ${v.version} to Downloads", tint = Vault.Teal)
                                    }
                                }
                            }
                        }
                    }
                }
                if (!d.canEdit) {
                    Text(
                        "Only the person who uploaded this document can change, replace or delete it.",
                        style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    // ---- Dialogs and sheets
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete this document?",
            text = "\"${d?.title}\" and all its versions will be removed for everyone it's shared with. This can't be undone.",
            confirm = "Delete",
            onConfirm = { confirmDelete = false; vm.delete() },
            onDismiss = { confirmDelete = false },
        )
    }
    s.replacing?.let { f ->
        AlertDialog(
            onDismissRequest = { if (s.replaceProgress == null) vm.cancelReplace() },
            containerColor = Vault.Cream,
            title = { Text("Upload a new version?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FileTile(f.mimeType)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(f.name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (f.sizeBytes > 0) Text(formatBytes(f.sizeBytes), style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                        }
                    }
                    Text(
                        "This becomes version ${(d?.versions?.maxOfOrNull { it.version } ?: 1) + 1}. The current file is kept, so you can still open it later.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    s.replaceProgress?.let { p ->
                        LinearProgressIndicator(progress = { p }, color = Vault.Teal, trackColor = Vault.Parchment, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = vm::confirmReplace, enabled = s.replaceProgress == null, modifier = Modifier.height(48.dp)) {
                    Text(if (s.replaceProgress == null) "Upload" else "Uploading…", style = MaterialTheme.typography.labelLarge, color = Vault.Teal)
                }
            },
            dismissButton = {
                TextButton(onClick = vm::cancelReplace, enabled = s.replaceProgress == null, modifier = Modifier.height(48.dp)) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = Vault.InkSecondary)
                }
            },
        )
    }
    if (showVisibility && d != null) {
        VisibilitySheet(
            current = Visibility.fromApi(d.visibility), currentAllowed = d.allowedUserIds.toSet(),
            members = s.members, membersLoading = s.membersLoading, error = s.membersError,
            loadMembers = vm::loadMembers,
            onDone = { v, allowed -> showVisibility = false; vm.setVisibility(v, allowed) },
            onDismiss = { showVisibility = false },
            title = "Who can see this document?",
        )
    }
}

@Composable
private fun Preview(d: DocumentDto, s: DocumentDetailState, onViewFull: () -> Unit, onRetry: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val frame = Modifier.fillMaxWidth().height(240.dp).clip(shape).background(Color(0xFF2B2A27)).border(1.dp, Vault.Border, shape)
    when (FileKind.of(d.mimeType)) {
        FileKind.IMAGE -> Surface(onClick = onViewFull, shape = shape, color = Color.Transparent) {
            Box(frame) {
                SubcomposeAsyncImage(
                    model = ApiUrls.documentFile(d.id, d.version), contentDescription = d.title, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                    loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) } },
                    error = { NoPreview("This photo can't be shown here. Tap “Open”.", dark = true) },
                )
                ViewFullHint(Modifier.align(Alignment.BottomStart))
            }
        }
        FileKind.PDF -> Surface(onClick = { if (s.previewFile != null) onViewFull() }, shape = shape, color = Color.Transparent) {
            Box(frame) {
                when {
                    s.previewFile != null -> {
                        Box(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 12.dp), contentAlignment = Alignment.TopCenter) {
                            PdfPageImage(s.previewFile, 0, Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)))
                        }
                        s.pageCount?.let { n ->
                            Text(
                                "$n page${if (n == 1) "" else "s"}", style = MaterialTheme.typography.labelSmall, color = Color.White,
                                modifier = Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                        ViewFullHint(Modifier.align(Alignment.BottomStart))
                    }
                    s.previewError != null -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        NoPreview(s.previewError, dark = true)
                        TextButton(onClick = onRetry, modifier = Modifier.height(48.dp)) { Text("Try again", color = Color.White, style = MaterialTheme.typography.labelLarge) }
                    }
                    else -> Column(Modifier.fillMaxSize().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text("Loading preview…", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(progress = { s.previewProgress }, color = Color.White, trackColor = Color.White.copy(alpha = 0.2f), modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)))
                    }
                }
            }
        }
        else -> Box(
            Modifier.fillMaxWidth().clip(shape).background(Color.White).border(1.dp, Vault.Border, shape).padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FileTile(d.mimeType, width = 64.dp, height = 76.dp)
                Spacer(Modifier.height(10.dp))
                Text(
                    "${FileKind.of(d.mimeType).badge} files open in another app on your phone. Tap “Open” below.",
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ViewFullHint(modifier: Modifier) {
    Row(
        modifier.padding(10.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.ZoomIn, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Tap to view full screen", style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}

@Composable
private fun NoPreview(text: String, dark: Boolean) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = if (dark) Color.White else Vault.InkSecondary, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
}

@Composable
private fun InfoRow(label: String, value: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, modifier = Modifier.width(112.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { value() }
    }
}

@Composable
private fun Value(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Vault.BorderLight))
}

/** File types the picker offers: PDF, photos, Word and Excel. */
val DOCUMENT_MIME_TYPES = arrayOf(
    "application/pdf",
    "image/*",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
)
