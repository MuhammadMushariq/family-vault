package com.example.familyvault.feature.family

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.FamilyDto
import com.example.familyvault.core.network.InviteDto
import com.example.familyvault.core.network.MemberDto
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.feature.stories.ConfirmDialog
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

data class MembersState(
    val family: FamilyDto? = null,
    val members: List<MemberDto> = emptyList(),
    val invite: InviteDto? = null,
    val query: String = "",
    val loading: Boolean = true,
    val error: String? = null,
    val regenerating: Boolean = false,
    val removingId: String? = null,
) {
    val iStartedIt: Boolean get() = members.any { it.isYou && it.isCreator }
    val shown: List<MemberDto> get() {
        val q = query.trim()
        val list = if (q.isEmpty()) members else members.filter { it.displayName.contains(q, ignoreCase = true) }
        // You first, then the family's starter, then everyone else by name.
        return list.sortedWith(compareByDescending<MemberDto> { it.isYou }.thenByDescending { it.isCreator }.thenBy { it.displayName.lowercase() })
    }
}

@HiltViewModel
class MembersViewModel @Inject constructor(private val families: FamilyRepository) : ViewModel() {
    private val _state = MutableStateFlow(MembersState())
    val state = _state.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = it.members.isEmpty(), error = null) }
        val fam = families.current()
        val members = families.members()
        val invite = families.invite()
        _state.update {
            it.copy(
                family = fam.getOrNull() ?: it.family,
                members = members.getOrNull() ?: it.members,
                invite = invite.getOrNull() ?: it.invite,
                loading = false,
                error = (members.exceptionOrNull() ?: fam.exceptionOrNull())?.message,
            )
        }
    }

    fun onQuery(q: String) = _state.update { it.copy(query = q) }

    fun regenerate() {
        _state.update { it.copy(regenerating = true) }
        viewModelScope.launch {
            families.regenerateInvite()
                .onSuccess { inv -> _state.update { it.copy(invite = inv) }; _messages.emit("New code ready. The old code no longer works.") }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't make a new code.") }
            _state.update { it.copy(regenerating = false) }
        }
    }

    fun remove(m: MemberDto) {
        _state.update { it.copy(removingId = m.id) }
        viewModelScope.launch {
            families.removeMember(m.id)
                .onSuccess {
                    _state.update { s -> s.copy(members = s.members.filterNot { it.id == m.id }) }
                    _messages.emit("${m.displayName} was removed from the family.")
                }
                .onFailure { e -> _messages.emit(e.message ?: "Couldn't remove ${m.displayName}.") }
            _state.update { it.copy(removingId = null) }
        }
    }
}

private fun day(iso: String, pattern: String = "d MMM yyyy") = runCatching {
    DateTimeFormatter.ofPattern(pattern).withZone(ZoneId.systemDefault()).format(Instant.parse(iso))
}.getOrDefault("")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MembersScreen(onBack: () -> Unit, onOpenPerson: (String) -> Unit, vm: MembersViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var openMemberId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<MemberDto?>(null) }
    var confirmNewCode by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = { VaultTopBar("Members", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = Vault.Cream,
    ) { padding ->
        when {
            s.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            s.error != null && s.members.isEmpty() -> MessageState("Couldn't load members", s.error!!, icon = Icons.Outlined.CloudOff, actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize().padding(padding))
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                item {
                    Text(
                        "${s.members.size} ${if (s.members.size == 1) "person uses" else "people use"} the app in ${s.family?.name ?: "this family"}",
                        style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary,
                    )
                }

                // ---- Invite code
                s.invite?.let { inv ->
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFFFAF0E4), Color(0xFFF3E5D4))))
                                .border(1.dp, Color(0xFFDFCBB5), RoundedCornerShape(20.dp)).padding(16.dp),
                        ) {
                            Text("INVITE CODE", style = MaterialTheme.typography.labelSmall, color = Vault.Terracotta)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(inv.code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Vault.TealDark, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(inv.code)); scope.launch { snackbar.showSnackbar("Code copied") } },
                                    modifier = Modifier.size(48.dp),
                                ) { Icon(Icons.Outlined.ContentCopy, "Copy code", tint = Vault.TealDark) }
                            }
                            Text(
                                "Anyone with this code can join straight away. Valid until ${day(inv.expiresAt)}.",
                                style = MaterialTheme.typography.bodySmall, color = Color(0xFF786656),
                            )
                            Spacer(Modifier.height(12.dp))
                            PrimaryButton("Share invite", onClick = { shareInvite(context, inv.code, inv.familyName) }, icon = Icons.Outlined.Share)
                            TextButton(onClick = { confirmNewCode = true }, enabled = !s.regenerating, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                Icon(Icons.Outlined.Refresh, null, tint = Vault.Terracotta, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (s.regenerating) "Making a new code…" else "Get a new code", style = MaterialTheme.typography.labelLarge, color = Vault.Terracotta)
                            }
                        }
                    }
                }

                // ---- Members
                item {
                    OutlinedTextField(
                        value = s.query, onValueChange = vm::onQuery, singleLine = true,
                        placeholder = { Text("Search by name", style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) },
                        leadingIcon = { Icon(Icons.Filled.Search, null, tint = Vault.InkSecondary) },
                        trailingIcon = if (s.query.isNotEmpty()) { { IconButton(onClick = { vm.onQuery("") }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Close, "Clear", tint = Vault.InkSecondary) } } } else null,
                        textStyle = MaterialTheme.typography.bodyLarge, shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border, focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                items(s.shown, key = { it.id }) { m -> MemberRow(m, onClick = { openMemberId = m.id }) }
                if (s.shown.isEmpty()) item { Text("No one matches \"${s.query.trim()}\".", style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) }

                item {
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.Info, null, tint = Vault.Teal, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Everyone in the family has the same permissions. The person who started the family is the only one who can remove members or delete the family.",
                            style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
                        )
                    }
                }
            }
        }
    }

    // ---- Member sheet
    s.members.firstOrNull { it.id == openMemberId }?.let { m ->
        ModalBottomSheet(onDismissRequest = { openMemberId = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Vault.Cream) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PersonAvatar(m.displayName, memberPhoto(m), size = 56.dp, ring = Color.White)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(m.displayName + if (m.isYou) " (you)" else "", style = MaterialTheme.typography.titleLarge)
                        Text(memberSubtitle(m), style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                    }
                }
                if (m.profileId != null) {
                    SheetAction(Icons.Outlined.AccountTree, "Open in the family tree", Vault.Teal) { openMemberId = null; onOpenPerson(m.profileId) }
                } else {
                    Text(
                        if (m.isYou) "Tip: find yourself in the Tree and tap “This is me”, so your photo and profile show here."
                        else "${m.displayName} hasn't linked themselves to a person in the tree yet.",
                        style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted,
                    )
                }
                if (s.iStartedIt && !m.isYou) {
                    SheetAction(Icons.Outlined.PersonRemove, "Remove ${m.displayName} from the family", Vault.Error) { openMemberId = null; confirmRemove = m }
                }
            }
        }
    }

    confirmRemove?.let { m ->
        ConfirmDialog(
            title = "Remove ${m.displayName}?",
            text = "${m.displayName} will no longer be able to open ${s.family?.name ?: "this family"}. Photos, stories and other things they added stay in the family. You can invite them again later.",
            confirm = "Remove",
            onConfirm = { confirmRemove = null; vm.remove(m) },
            onDismiss = { confirmRemove = null },
        )
    }
    if (confirmNewCode) {
        ConfirmDialog(
            title = "Make a new invite code?",
            text = "The current code will stop working straight away. Do this if the code was shared with someone it shouldn't have been.",
            confirm = "New code",
            onConfirm = { confirmNewCode = false; vm.regenerate() },
            onDismiss = { confirmNewCode = false },
        )
    }
}

fun memberPhoto(m: MemberDto): String? = if (m.hasPhoto && m.profileId != null) ApiUrls.profilePhoto(m.profileId, m.photoVersion.orEmpty()) else null

private fun memberSubtitle(m: MemberDto) = listOfNotNull(
    if (m.isCreator) "Started this family" else null,
    day(m.joinedAt, "MMM yyyy").takeIf { it.isNotEmpty() }?.let { "Joined $it" },
).joinToString(" · ")

@Composable
private fun MemberRow(m: MemberDto, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = if (m.isYou) Color(0xFFFDFBF7) else Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 68.dp).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            PersonAvatar(m.displayName, memberPhoto(m), size = 44.dp, ring = if (m.isYou) Vault.TealSoft else null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (m.isYou) Text("  (you)", style = MaterialTheme.typography.labelMedium, color = Vault.Teal)
                }
                Text(memberSubtitle(m), style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 1)
            }
            Icon(Icons.Filled.ChevronRight, null, tint = Vault.InkMuted)
        }
    }
}

@Composable
private fun SheetAction(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, color: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = color, modifier = Modifier.weight(1f))
        }
    }
}
