package com.example.familyvault.feature.documents

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.MemberDto
import com.example.familyvault.core.network.ProfileDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.DocumentCategory
import com.example.familyvault.data.DocumentEdit
import com.example.familyvault.data.DocumentRepository
import com.example.familyvault.data.ExpiryDate
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.data.NewDocument
import com.example.familyvault.data.PartialResult
import com.example.familyvault.data.PickedFile
import com.example.familyvault.data.ProfileRepository
import com.example.familyvault.data.Visibility
import com.example.familyvault.data.formatBytes
import com.example.familyvault.feature.memory.VisibilitySheet
import com.example.familyvault.feature.stories.ConfirmDialog
import com.example.familyvault.feature.stories.SpeakerSheet
import com.example.familyvault.navigation.UploadDocumentRoute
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

data class UploadDocumentState(
    val isEdit: Boolean = false,
    val loadingExisting: Boolean = false,
    val loadError: String? = null,
    val file: PickedFile? = null,
    val fileError: String? = null,
    val title: String = "",
    val titleError: String? = null,
    val category: DocumentCategory = DocumentCategory.OTHER,
    val person: ProfileDto? = null,
    val documentDate: String = "",
    val documentDateError: String? = null,
    val expiry: String = "",
    val expiryError: String? = null,
    val description: String = "",
    // Documents are private by default (agreed rule).
    val visibility: Visibility = Visibility.ONLY_ME,
    val allowed: List<MemberDto> = emptyList(),
    val error: String? = null,
    val saving: Boolean = false,
    val progress: Float = 0f,
    val dirty: Boolean = false,
    val people: List<ProfileDto> = emptyList(),
    val peopleLoading: Boolean = false,
    val members: List<MemberDto> = emptyList(),
    val membersLoading: Boolean = false,
    val pickerError: String? = null,
)

@HiltViewModel
class UploadDocumentViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val docs: DocumentRepository,
    private val profiles: ProfileRepository,
    private val families: FamilyRepository,
) : ViewModel() {
    private val route = savedState.toRoute<UploadDocumentRoute>()
    private val _state = MutableStateFlow(
        UploadDocumentState(
            isEdit = route.documentId != null,
            loadingExisting = route.documentId != null,
            category = route.category?.let { DocumentCategory.from(it) } ?: DocumentCategory.OTHER,
        ),
    )
    val state = _state.asStateFlow()
    private val _done = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val done = _done.asSharedFlow()
    /** Where the camera saves the photo, kept across the camera app opening. */
    var pendingCameraUri: Uri? = null

    init {
        loadPeople()
        route.documentId?.let(::loadExisting)
    }

    private fun loadPeople() = viewModelScope.launch {
        _state.update { it.copy(peopleLoading = true) }
        profiles.list()
            .onSuccess { list -> _state.update { s -> s.copy(people = list, person = s.person ?: list.firstOrNull { it.id == route.personId }) } }
            .onFailure { e -> _state.update { it.copy(pickerError = e.message) } }
        _state.update { it.copy(peopleLoading = false) }
    }

    fun retryLoad() { route.documentId?.let(::loadExisting) }

    private fun loadExisting(id: String) = viewModelScope.launch {
        _state.update { it.copy(loadingExisting = true, loadError = null) }
        docs.get(id)
            .onSuccess { d ->
                val allowed = if (d.visibility == Visibility.SELECTED.api && d.allowedUserIds.isNotEmpty()) {
                    families.members().getOrNull().orEmpty().filter { it.id in d.allowedUserIds }
                } else emptyList()
                _state.update {
                    it.copy(
                        loadingExisting = false,
                        title = d.title,
                        category = DocumentCategory.from(d.category),
                        person = d.person?.let { p -> ProfileDto(id = p.id, familyId = d.familyId, fullName = p.fullName, hasPhoto = p.hasPhoto, updatedAt = p.updatedAt) },
                        documentDate = PartialDate.toInput(d.documentDate),
                        expiry = ExpiryDate.toInput(d.expiryDate),
                        description = d.description.orEmpty(),
                        visibility = Visibility.fromApi(d.visibility),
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

    private fun edit(f: (UploadDocumentState) -> UploadDocumentState) = _state.update { f(it).copy(dirty = true) }

    fun newCameraUri(): Uri = docs.newCameraUri().also { pendingCameraUri = it }

    fun onFilePicked(uri: Uri?, fromCamera: Boolean) {
        if (uri == null) return
        viewModelScope.launch {
            docs.describe(uri)
                .onSuccess { f ->
                    edit { s ->
                        val suggested = if (fromCamera) "" else f.name.substringBeforeLast('.').replace('_', ' ').replace('-', ' ').trim()
                        s.copy(
                            file = if (fromCamera) f.copy(name = "Photo of document.jpg", mimeType = "image/jpeg") else f,
                            fileError = null,
                            // Suggest a title from the file name, but never overwrite what the user typed.
                            title = s.title.ifBlank { suggested.take(150) },
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(fileError = e.message) } }
        }
    }

    fun onCameraResult(saved: Boolean) {
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (saved && uri != null) onFilePicked(uri, fromCamera = true)
    }

    fun removeFile() = edit { it.copy(file = null) }
    fun onTitle(v: String) = edit { it.copy(title = v, titleError = null) }
    fun onCategory(c: DocumentCategory) = edit { it.copy(category = c) }
    fun onPerson(p: ProfileDto?) = edit { it.copy(person = p) }
    fun onDocumentDate(v: String) = edit { it.copy(documentDate = v, documentDateError = null) }
    fun onExpiry(v: String) = edit { it.copy(expiry = v, expiryError = null) }
    fun onDescription(v: String) = edit { it.copy(description = v) }
    fun setVisibility(v: Visibility, allowed: List<MemberDto>) = edit { it.copy(visibility = v, allowed = allowed, error = null) }

    fun save() {
        val s = _state.value
        if (s.saving) return
        val docDate = PartialDate.parse(s.documentDate)
        val expiry = ExpiryDate.parse(s.expiry)
        val next = s.copy(
            fileError = if (!s.isEdit && s.file == null) "Please choose a file or take a photo of the document." else null,
            titleError = if (s.title.isBlank()) "Please give this document a title, e.g. \"Ahmed's Birth Certificate\"" else null,
            documentDateError = (docDate as? PartialDate.Parsed.Invalid)?.message,
            expiryError = (expiry as? PartialResult.Invalid)?.message,
            error = if (s.visibility == Visibility.SELECTED && s.allowed.isEmpty()) "Choose at least one person who can see this document." else null,
        )
        if (listOf(next.fileError, next.titleError, next.documentDateError, next.expiryError, next.error).any { it != null }) {
            _state.value = next
            return
        }
        val dateValue = (docDate as PartialDate.Parsed.Ok).value
        val expiryValue = (expiry as PartialResult.Ok).value
        _state.value = next.copy(saving = true, progress = 0f)
        viewModelScope.launch {
            val editId = route.documentId
            val result = if (editId != null) {
                docs.update(editId, DocumentEdit(s.title, s.category, s.person?.id, dateValue, expiryValue, s.description, s.visibility, s.allowed.map { it.id }))
            } else {
                docs.upload(
                    NewDocument(s.file!!, s.title, s.category, s.person?.id, dateValue, expiryValue, s.description, s.visibility, s.allowed.map { it.id }),
                ) { p -> _state.update { it.copy(progress = p) } }
            }
            result
                .onSuccess { d -> _state.update { it.copy(dirty = false) }; _done.emit(d.id) }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(saving = false) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UploadDocumentScreen(onSaved: (String) -> Unit, onClose: () -> Unit, vm: UploadDocumentViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var showPeople by remember { mutableStateOf(false) }
    var showVisibility by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    // Survives the camera app opening (the activity may be recreated).
    var cameraUriText by rememberSaveable { mutableStateOf<String?>(null) }

    val chooseFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.onFilePicked(it, fromCamera = false) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        if (vm.pendingCameraUri == null) vm.pendingCameraUri = cameraUriText?.let(Uri::parse)
        vm.onCameraResult(saved)
        cameraUriText = null
    }
    LaunchedEffect(Unit) { vm.done.collect(onSaved) }

    val tryClose: () -> Unit = { if (!s.saving) { if (s.dirty) confirmDiscard = true else onClose() } }
    BackHandler { tryClose() }

    Scaffold(
        topBar = { VaultTopBar(if (s.isEdit) "Edit document" else "Upload document", onBack = tryClose, closeIcon = true, backEnabled = !s.saving) },
        bottomBar = {
            if (!s.loadingExisting && s.loadError == null) {
                Column(Modifier.background(Color.White).navigationBarsPadding().imePadding().padding(16.dp)) {
                    if (s.saving && !s.isEdit) {
                        LinearProgressIndicator(
                            progress = { s.progress }, color = Vault.Teal, trackColor = Vault.Parchment,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    PrimaryButton(
                        if (s.isEdit) "Save Changes" else "Upload Document",
                        onClick = vm::save, loading = s.saving,
                        loadingText = if (s.isEdit) "Saving…" else "Uploading ${(s.progress * 100).toInt()}%",
                        icon = Icons.Outlined.CloudUpload,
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
            MessageState("Couldn't open this document", it, icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = vm::retryLoad, modifier = Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // ---- The file (only when uploading; replacing a file is done from the document's page)
            if (!s.isEdit) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)
                        .border(2.dp, if (s.fileError != null) Vault.Error else Vault.TealSoftBorder, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val f = s.file
                    if (f != null) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Vault.Parchment).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FileTile(f.mimeType)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (f.sizeBytes > 0) Text(formatBytes(f.sizeBytes), style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                            }
                            IconButton(onClick = vm::removeFile, enabled = !s.saving, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.Close, "Remove file", tint = Vault.InkSecondary)
                            }
                        }
                    } else {
                        Text("Add the document", style = MaterialTheme.typography.titleSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PickButton(Icons.Outlined.FolderOpen, if (f == null) "Choose file" else "Choose another", Modifier.weight(1f), !s.saving) {
                            chooseFile.launch(DOCUMENT_MIME_TYPES)
                        }
                        PickButton(Icons.Outlined.PhotoCamera, "Take a photo", Modifier.weight(1f), !s.saving) {
                            val uri = vm.newCameraUri()
                            cameraUriText = uri.toString()
                            takePhoto.launch(uri)
                        }
                    }
                    Text("PDF, photos, Word or Excel files · up to 25 MB", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted)
                    s.fileError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Vault.Error) }
                }
            }

            VaultTextField(
                value = s.title, onValueChange = vm::onTitle, label = "Title", tag = FieldTag.Required,
                placeholder = "e.g. Ahmed's Birth Certificate", error = s.titleError, enabled = !s.saving,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            // ---- Category
            Column {
                Text("Category", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DocumentCategory.entries.forEach { c ->
                        val on = s.category == c
                        val st = categoryStyle(c)
                        FilterChip(
                            selected = on, onClick = { vm.onCategory(c) }, enabled = !s.saving,
                            label = { Text(c.label, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = { Icon(st.icon, null, modifier = Modifier.size(18.dp), tint = if (on) Color.White else st.tint) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(containerColor = Color.White, selectedContainerColor = Vault.Teal, selectedLabelColor = Color.White),
                            modifier = Modifier.heightIn(min = 44.dp),
                        )
                    }
                }
                Text(s.category.hint, style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
            }

            // ---- Who it's about
            Column {
                Text("Who is this document about?", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 6.dp))
                Surface(
                    onClick = { showPeople = true }, enabled = !s.saving,
                    shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val p = s.person
                        if (p != null) PersonAvatar(p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null, size = 40.dp, ring = Vault.Teal)
                        else Box(Modifier.size(40.dp).background(Vault.Parchment, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.PersonOff, null, tint = Vault.InkSecondary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(p?.fullName ?: "Choose a person (optional)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(if (p == null) "Choose" else "Change", style = MaterialTheme.typography.labelMedium, color = Vault.Terracotta)
                    }
                }
                Text("It will also be listed on their profile, for people who can see it.", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
            }

            VaultTextField(
                value = s.documentDate, onValueChange = vm::onDocumentDate, label = "Date on the document", tag = FieldTag.Optional,
                placeholder = "e.g. 1968 or 12/03/1968", error = s.documentDateError, enabled = !s.saving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            VaultTextField(
                value = s.expiry, onValueChange = vm::onExpiry, label = "Expiry date", tag = FieldTag.Optional,
                placeholder = "For passports and ID cards, e.g. 19/08/2031", error = s.expiryError, enabled = !s.saving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            VaultTextField(
                value = s.description, onValueChange = vm::onDescription, label = "Notes", tag = FieldTag.Optional,
                placeholder = "Where the original is kept, what it's needed for…",
                singleLine = false, minLines = 2, enabled = !s.saving,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            // ---- Who can see it: three large choices
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Who can see this document?", style = MaterialTheme.typography.labelMedium)
                VisibilityOption(
                    Visibility.ONLY_ME, s.visibility, enabled = !s.saving,
                    description = "Private. Best for medical, financial and ID papers.", badge = "Default",
                ) { vm.setVisibility(Visibility.ONLY_ME, emptyList()) }
                VisibilityOption(
                    Visibility.SELECTED, s.visibility, enabled = !s.saving,
                    description = if (s.visibility == Visibility.SELECTED && s.allowed.isNotEmpty()) s.allowed.joinToString { it.displayName } + " · tap to change"
                    else "Choose exactly who can see it.",
                ) { showVisibility = true }
                VisibilityOption(
                    Visibility.FAMILY, s.visibility, enabled = !s.saving,
                    description = "Everyone in the family. Good for shared certificates.",
                ) { vm.setVisibility(Visibility.FAMILY, emptyList()) }
                Text(
                    "Only you can edit, replace or delete this document later.",
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted, modifier = Modifier.padding(start = 4.dp),
                )
            }

            s.error?.let { InfoNote(it, tone = NoteTone.Error) }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showPeople) {
        SpeakerSheet(
            people = s.people, loading = s.peopleLoading, error = s.pickerError, selectedId = s.person?.id,
            onPick = { vm.onPerson(it); showPeople = false }, onDismiss = { showPeople = false },
            title = "Who is this document about?",
            subtitle = "Pick the person from your family tree.",
            noneLabel = "No one in particular",
            noneSubtitle = "A family record, or they're not in the tree yet",
        )
    }
    if (showVisibility) {
        VisibilitySheet(
            current = Visibility.SELECTED, currentAllowed = s.allowed.map { it.id }.toSet(),
            members = s.members, membersLoading = s.membersLoading, error = s.pickerError,
            loadMembers = vm::loadMembers,
            onDone = { v, allowed -> vm.setVisibility(v, allowed); showVisibility = false },
            onDismiss = { showVisibility = false },
            title = "Who can see this document?",
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = if (s.isEdit) "Discard your changes?" else "Discard this upload?",
            text = if (s.isEdit) "Your changes haven't been saved." else "The document hasn't been uploaded yet.",
            confirm = "Discard",
            onConfirm = { confirmDiscard = false; onClose() },
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun PickButton(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(14.dp), color = Vault.Parchment, border = BorderStroke(1.dp, Vault.Border), modifier = modifier) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = Vault.Teal)
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = Vault.TealDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun VisibilityOption(
    v: Visibility,
    current: Visibility,
    enabled: Boolean,
    description: String,
    badge: String? = null,
    onClick: () -> Unit,
) {
    val on = v == current
    val st = visibilityStyle(v)
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(16.dp),
        color = if (on) st.background else Color.White,
        border = BorderStroke(if (on) 2.dp else 1.dp, if (on) st.text else Vault.Border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 4.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = on, onClick = onClick, enabled = enabled, colors = RadioButtonDefaults.colors(selectedColor = st.text))
            Icon(visibilityIconFor(v), null, tint = if (on) st.text else Vault.InkSecondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(v.label, style = MaterialTheme.typography.titleSmall, color = if (on) st.text else Vault.Ink, modifier = Modifier.weight(1f))
                    badge?.let {
                        Text(
                            it.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = st.text,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White).border(1.dp, st.border, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(description, style = MaterialTheme.typography.bodySmall, color = if (on) st.text else Vault.InkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
