package com.example.familyvault.feature.family

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil.compose.AsyncImage
import com.example.familyvault.core.network.InviteDto
import com.example.familyvault.data.AuthRepository
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.navigation.FamilyCreatedRoute
import com.example.familyvault.ui.components.FieldTag
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.components.VaultLogo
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

/** Opens the phone's share sheet (WhatsApp, SMS, email…) with the invite code and simple instructions. */
fun shareInvite(context: Context, code: String, familyName: String) {
    val text = "Join $familyName on Family Vault, our private family archive.\n\n" +
        "1. Install Family Vault and create an account\n" +
        "2. Tap \"Join my family\"\n" +
        "3. Enter this code: $code"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share invite"))
}

// =================================================================== 1. Choose: create or join

@HiltViewModel
class FamilySetupViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {
    val firstName: String = auth.userName.trim().split(" ").firstOrNull().orEmpty()
    fun logout(done: () -> Unit) = viewModelScope.launch { auth.logout(); done() }
}

@Composable
fun FamilySetupScreen(
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onLoggedOut: () -> Unit,
    vm: FamilySetupViewModel = hiltViewModel(),
) {
    Scaffold(containerColor = Vault.Cream) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            VaultLogo(size = 56.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                if (vm.firstName.isNotEmpty()) "Welcome, ${vm.firstName}!" else "Welcome!",
                style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
            )
            Text("Let's set up your family space", style = MaterialTheme.typography.bodyLarge, color = Vault.InkSecondary)
            Spacer(Modifier.height(28.dp))

            ChoiceCard(
                icon = Icons.Outlined.Park,
                iconBg = Vault.TealSoft, iconTint = Vault.Teal,
                title = "Create a new family",
                body = "Start your family's private archive and invite relatives",
                footer = "Photos, people and family stories",
                highlighted = true,
                badge = "Recommended",
                onClick = onCreate,
            )
            Spacer(Modifier.height(16.dp))
            ChoiceCard(
                icon = Icons.Outlined.Key,
                iconBg = Vault.TerracottaSoft, iconTint = Vault.Terracotta,
                title = "Join my family",
                body = "Have an invite code from a relative? Join their archive",
                footer = "Enter the code a relative shared with you",
                onClick = onJoin,
            )

            Spacer(Modifier.height(28.dp))
            InfoNote(
                bold = "Your family space is private.",
                text = "Only invited members can see your photos and stories.",
                icon = Icons.Outlined.Lock, tone = NoteTone.Success,
            )
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = { vm.logout(onLoggedOut) }, modifier = Modifier.height(48.dp)) {
                Text("Not you? Log out", style = MaterialTheme.typography.labelMedium, color = Vault.InkSecondary)
            }
        }
    }
}

@Composable
private fun ChoiceCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    body: String,
    footer: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    badge: String? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        border = BorderStroke(2.dp, if (highlighted) Vault.Teal else Vault.Border),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(iconBg), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    if (badge != null) {
                        Text(
                            badge.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = Vault.TealDark,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Vault.TealSoft).padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary)
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Vault.BorderLight))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(footer, style = MaterialTheme.typography.labelSmall, color = if (highlighted) Vault.Teal else Vault.InkSecondary, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Vault.InkSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// =================================================================== 2. Create family

data class CreateFamilyState(
    val name: String = "",
    val description: String = "",
    val cover: Uri? = null,
    val nameError: String? = null,
    val error: String? = null,
    val loading: Boolean = false,
)

@HiltViewModel
class CreateFamilyViewModel @Inject constructor(private val families: FamilyRepository) : ViewModel() {
    private val _state = MutableStateFlow(CreateFamilyState())
    val state = _state.asStateFlow()
    private val _created = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val created = _created.asSharedFlow()

    fun onName(v: String) = _state.update { it.copy(name = v, nameError = null) }
    fun onDescription(v: String) = _state.update { it.copy(description = v) }
    fun onCover(uri: Uri?) { if (uri != null) _state.update { it.copy(cover = uri) } }

    fun create() {
        val s = _state.value
        if (s.loading) return
        if (s.name.isBlank()) { _state.update { it.copy(nameError = "Please enter a family name") }; return }
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            families.create(s.name, s.description, s.cover)
                .onSuccess { _created.emit(it.id) }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(loading = false) }
        }
    }
}

@Composable
fun CreateFamilyScreen(onBack: () -> Unit, onCreated: (String) -> Unit, vm: CreateFamilyViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onCover(it) }
    LaunchedEffect(Unit) { vm.created.collect(onCreated) }

    Scaffold(
        topBar = { VaultTopBar("Create your family", onBack = onBack, backEnabled = !state.loading) },
        bottomBar = {
            Box(Modifier.background(Vault.Cream).navigationBarsPadding().imePadding().padding(16.dp)) {
                PrimaryButton("Create Family", onClick = vm::create, loading = state.loading, loadingText = "Creating…", icon = Icons.AutoMirrored.Filled.ArrowForward)
            }
        },
        containerColor = Vault.Cream,
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PhotoCircle(
                uri = state.cover,
                label = "Add photo",
                caption = "Optional family or crest photo",
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !state.loading,
            )
            VaultTextField(
                value = state.name, onValueChange = vm::onName, label = "Family name", tag = FieldTag.Required,
                placeholder = "e.g. The Khan Family", error = state.nameError, enabled = !state.loading,
                helper = "This is the name everyone will see",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )
            VaultTextField(
                value = state.description, onValueChange = vm::onDescription, label = "Family description", tag = FieldTag.Optional,
                placeholder = "e.g. Preserving our memories, recipes and stories across generations.",
                singleLine = false, minLines = 3, enabled = !state.loading,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            state.error?.let { InfoNote(it, tone = NoteTone.Error) }
        }
    }
}

/** Round dashed photo picker used for the family cover and people's photos. */
@Composable
fun PhotoCircle(
    uri: Any?,
    label: String,
    caption: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    size: androidx.compose.ui.unit.Dp = 104.dp,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size + 8.dp)) {
            Box(
                Modifier.size(size).clip(CircleShape).background(Color.White)
                    .border(2.dp, Vault.Teal.copy(alpha = 0.5f), CircleShape)
                    .clickable(enabled = enabled, onClickLabel = label, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                if (uri != null) {
                    AsyncImage(model = uri, contentDescription = "Selected photo", contentScale = ContentScale.Crop, modifier = Modifier.size(size))
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = Vault.Teal, modifier = Modifier.size(30.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
                    }
                }
            }
            Box(
                Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(Vault.Teal).border(2.dp, Vault.Cream, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Text(caption, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
    }
}

// =================================================================== 3. Family created + invite code

sealed interface InviteState {
    data object Loading : InviteState
    data class Ready(val invite: InviteDto) : InviteState
    data class Error(val message: String) : InviteState
}

@HiltViewModel
class FamilyCreatedViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val families: FamilyRepository,
) : ViewModel() {
    private val familyId = savedState.toRoute<FamilyCreatedRoute>().familyId
    private val _state = MutableStateFlow<InviteState>(InviteState.Loading)
    val state = _state.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _state.value = InviteState.Loading
        families.invite(familyId)
            .onSuccess { _state.value = InviteState.Ready(it) }
            .onFailure { _state.value = InviteState.Error(it.message ?: "") }
    }
}

@Composable
fun FamilyCreatedScreen(onContinue: () -> Unit, vm: FamilyCreatedViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = Vault.Cream) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Box(Modifier.size(88.dp).clip(CircleShape).background(Vault.TealSoft).border(4.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = Vault.Teal, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(20.dp))
            when (val s = state) {
                InviteState.Loading -> CircularProgressIndicator(color = Vault.Teal)
                is InviteState.Error -> {
                    Text("Your family is ready!", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(12.dp))
                    InfoNote(s.message, tone = NoteTone.Error)
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("Try again", onClick = { vm.load() })
                }
                is InviteState.Ready -> {
                    Text(s.invite.familyName, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Text("is ready!", style = MaterialTheme.typography.headlineSmall, color = Vault.Teal)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Invite your relatives with this private code so they can join the archive.",
                        style = MaterialTheme.typography.bodyLarge, color = Vault.InkSecondary, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))
                    InviteCodeBox(s.invite.code) {
                        clipboard.setText(AnnotatedString(s.invite.code))
                        scope.launch { snackbar.showSnackbar("Code copied") }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Relatives install Family Vault, tap \"Join my family\" and enter this code.",
                        style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
            val ready = state as? InviteState.Ready
            if (ready != null) {
                PrimaryButton(
                    "Share Invite",
                    onClick = { shareInvite(context, ready.invite.code, ready.invite.familyName) },
                    icon = Icons.Outlined.Share,
                )
            }
            TextButton(onClick = onContinue, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("I'll do this later →", style = MaterialTheme.typography.labelLarge, color = Vault.Ink)
            }
        }
    }
}

/** The big, easy-to-read invite code with a copy button. Tapping the code also copies it. */
@Composable
fun InviteCodeBox(code: String, onCopy: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp), color = Color.White, border = BorderStroke(2.dp, Vault.Teal),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("FAMILY INVITE CODE", style = MaterialTheme.typography.labelSmall, color = Vault.InkSecondary)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                Text(
                    code,
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, letterSpacing = 2.sp,
                    color = Vault.TealDark,
                    modifier = Modifier.clickable(onClickLabel = "Copy code", onClick = onCopy).padding(4.dp),
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onCopy, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Vault.TealSoft)) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy code", tint = Vault.TealDark)
                }
            }
            Text("Tap the code to copy it", style = MaterialTheme.typography.labelSmall, color = Vault.Teal)
        }
    }
}

// =================================================================== 4. Join with code

data class JoinState(val code: String = "", val error: String? = null, val loading: Boolean = false)

@HiltViewModel
class JoinFamilyViewModel @Inject constructor(private val families: FamilyRepository) : ViewModel() {
    private val _state = MutableStateFlow(JoinState())
    val state = _state.asStateFlow()
    private val _joined = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val joined = _joined.asSharedFlow()

    // Only letters, digits and a dash; always uppercase so it matches what was shared.
    fun onCode(v: String) = _state.update {
        it.copy(code = v.uppercase().filter { c -> c.isLetterOrDigit() || c == '-' }.take(16), error = null)
    }

    fun join() {
        val s = _state.value
        if (s.loading) return
        if (s.code.length < 4) { _state.update { it.copy(error = "Please enter the full invite code") }; return }
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            families.join(s.code)
                .onSuccess { _joined.emit(Unit) }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(loading = false) }
        }
    }
}

@Composable
fun JoinFamilyScreen(
    onBack: () -> Unit,
    onJoined: () -> Unit,
    onCreateInstead: () -> Unit,
    vm: JoinFamilyViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.joined.collect { onJoined() } }

    Scaffold(topBar = { VaultTopBar("Join your family", onBack = onBack, backEnabled = !state.loading) }, containerColor = Vault.Cream) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)).background(Vault.TerracottaSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Key, contentDescription = null, tint = Vault.Terracotta, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text("Enter invite code", style = MaterialTheme.typography.titleLarge)
            Text(
                "Enter the invite code a family member shared with you",
                style = MaterialTheme.typography.bodyLarge, color = Vault.InkSecondary, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = state.code,
                onValueChange = vm::onCode,
                enabled = !state.loading,
                placeholder = { Text("e.g. KHAN-48QX7P", fontFamily = FontFamily.Monospace, fontSize = 20.sp, color = Vault.InkMuted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 3.sp, textAlign = TextAlign.Center,
                    color = if (state.error != null) Vault.ErrorText else Vault.TealDark,
                ),
                isError = state.error != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { vm.join() }),
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Vault.Teal, unfocusedBorderColor = Vault.Border, errorBorderColor = Vault.Error,
                    focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, errorContainerColor = Vault.ErrorBg,
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            )
            state.error?.let {
                Spacer(Modifier.height(10.dp))
                InfoNote(it, tone = NoteTone.Error)
            }
            Spacer(Modifier.height(24.dp))
            // No admins in this app, so point people to whoever invited them.
            InfoNote(
                bold = "Can't find the code?",
                text = "Ask the relative who invited you to open Family Vault, tap their picture at the top, then \"Invite family\".",
                icon = Icons.AutoMirrored.Outlined.HelpOutline,
            )
            Spacer(Modifier.height(32.dp))
            PrimaryButton("Join Family", onClick = vm::join, loading = state.loading, loadingText = "Joining…", icon = Icons.AutoMirrored.Filled.ArrowForward)
            TextButton(onClick = onCreateInstead, enabled = !state.loading, modifier = Modifier.height(48.dp)) {
                Text("Need to create a family instead?", style = MaterialTheme.typography.labelMedium, color = Vault.InkSecondary)
            }
        }
    }
}
