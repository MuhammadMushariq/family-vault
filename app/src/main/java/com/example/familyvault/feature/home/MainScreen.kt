package com.example.familyvault.feature.home

import androidx.compose.ui.unit.sp

import com.example.familyvault.data.ActivityRepository
import androidx.compose.runtime.LaunchedEffect
import com.example.familyvault.feature.family.SwitchFamilySheet
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.automirrored.outlined.HelpOutline

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.familyvault.feature.recipes.RecipeBookTab
import com.example.familyvault.feature.documents.DocumentsHomeTab
import com.example.familyvault.data.DocumentCategory
import androidx.compose.material.icons.outlined.FolderShared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.FamilyDto
import com.example.familyvault.core.network.InviteDto
import com.example.familyvault.data.AuthRepository
import com.example.familyvault.data.FamilyRepository
import com.example.familyvault.feature.family.InviteCodeBox
import com.example.familyvault.feature.family.shareInvite
import com.example.familyvault.feature.people.PeopleTab
import com.example.familyvault.feature.tree.TreeTab
import com.example.familyvault.feature.stories.StoriesTab
import com.example.familyvault.navigation.SaveStoryRoute
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Mic
import com.example.familyvault.data.Relation
import androidx.compose.material.icons.filled.Park
import com.example.familyvault.ui.components.InfoNote
import com.example.familyvault.ui.components.NoteTone
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.components.PrimaryButton
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class MainState(
    val family: FamilyDto? = null,
    val unseenActivity: Int = 0,
    val invite: InviteDto? = null,
    val inviteLoading: Boolean = false,
    val inviteError: String? = null,
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val families: FamilyRepository,
    private val auth: AuthRepository,
    private val activity: ActivityRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(MainState())
    val state = _state.asStateFlow()
    val userName: String get() = auth.userName

    init {
        loadFamily()
        loadUnseen()
        viewModelScope.launch { families.changes.collect { loadFamily() } }
        viewModelScope.launch { activity.seen.collect { _state.update { it.copy(unseenActivity = 0) } } }
    }

    fun loadFamily() = viewModelScope.launch {
        families.current().onSuccess { f -> _state.update { it.copy(family = f) } }
    }

    /** "3 new" next to Activity: things others added since you last looked. */
    fun loadUnseen() = viewModelScope.launch {
        activity.unseenCount().onSuccess { n -> _state.update { it.copy(unseenActivity = n) } }
    }

    fun loadInvite() = viewModelScope.launch {
        _state.update { it.copy(inviteLoading = true, inviteError = null) }
        families.invite()
            .onSuccess { inv -> _state.update { it.copy(invite = inv, inviteLoading = false) } }
            .onFailure { e -> _state.update { it.copy(inviteError = e.message, inviteLoading = false) } }
    }

    fun logout(done: () -> Unit) = viewModelScope.launch { auth.logout(); done() }
}

// Memories | Tree | Stories | More. People and Recipes live under More (and Documents will, later),
// so the bottom bar stays at four large, easy-to-hit tabs.
private enum class Tab(val label: String) { Memories("Memories"), Tree("Tree"), Stories("Stories"), More("More") }

/** Sections opened from the More tab. Saved as a name so it survives rotation. */
private enum class MoreSection { People, Recipes, Documents }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onAddPhoto: () -> Unit,
    onAddPerson: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenMemory: (String) -> Unit,
    onAddRelative: (profileId: String, relation: Relation) -> Unit,
    onRecordStory: () -> Unit,
    onOpenStory: (String) -> Unit,
    onImportedStory: (SaveStoryRoute) -> Unit,
    onAddRecipe: () -> Unit,
    onOpenRecipe: (String) -> Unit,
    onUploadDocument: () -> Unit,
    onOpenDocumentCategory: (DocumentCategory) -> Unit,
    onOpenDocument: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenMembers: () -> Unit,
    onOpenFamilySettings: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenHelp: () -> Unit,
    onSwitchedFamily: () -> Unit,
    onCreateFamily: () -> Unit,
    onJoinFamily: () -> Unit,
    onLoggedOut: () -> Unit,
    vm: MainViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var moreSectionName by rememberSaveable { mutableStateOf<String?>(null) }
    val moreSection = moreSectionName?.let { n -> MoreSection.entries.firstOrNull { it.name == n } }
    // Back from People/Recipes returns to the More list first.
    BackHandler(enabled = Tab.entries[tab] == Tab.More && moreSection != null) { moreSectionName = null }
    var showInvite by rememberSaveable { mutableStateOf(false) }
    var showSwitch by rememberSaveable { mutableStateOf(false) }
    // Which sections already have something in them. The floating button only appears there;
    // an empty section shows its own big "Add…" button instead, so there aren't two.
    var hasContent by remember { mutableStateOf(emptyMap<String, Boolean>()) }
    val reportContent: (String) -> (Boolean) -> Unit = { key -> { has -> hasContent = hasContent + (key to has) } }
    val snackbar = remember { SnackbarHostState() }
    // Refresh the "new" count whenever you come back to the main screen.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) { vm.loadUnseen(); vm.loadFamily() }
    }

    Scaffold(
        topBar = {
            FamilyHeader(
                family = state.family,
                userName = vm.userName,
                onSearch = onSearch,
                onAccount = onOpenAccount,
                onInvite = { showInvite = true; vm.loadInvite() },
                onLogout = { vm.logout(onLoggedOut) },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                Tab.entries.forEachIndexed { i, t ->
                    val selected = tab == i
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            // Tapping More again goes back to the More list.
                            if (t == Tab.More && tab == i) moreSectionName = null
                            tab = i
                        },
                        icon = {
                            androidx.compose.material3.BadgedBox(badge = {
                                if (t == Tab.More && state.unseenActivity > 0) androidx.compose.material3.Badge(containerColor = Vault.Terracotta, contentColor = Color.White) {
                                    Text(if (state.unseenActivity > 9) "9+" else "${state.unseenActivity}")
                                }
                            }) {
                            Icon(
                                when (t) {
                                    Tab.Memories -> if (selected) Icons.Filled.PhotoLibrary else Icons.Outlined.PhotoLibrary
                                    Tab.Tree -> if (selected) Icons.Filled.Park else Icons.Outlined.Park
                                    Tab.Stories -> if (selected) Icons.Filled.Mic else Icons.Outlined.Mic
                                    Tab.More -> if (selected) Icons.Filled.MoreHoriz else Icons.Outlined.MoreHoriz
                                },
                                contentDescription = null,
                            )
                            }
                        },
                        // One line, never "Memori / es": shrink slightly instead of wrapping.
                        label = { Text(t.label, style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, letterSpacing = 0.sp), maxLines = 1, softWrap = false) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Vault.Teal, selectedTextColor = Vault.Teal, indicatorColor = Vault.TealSoft,
                            unselectedIconColor = Vault.InkMuted, unselectedTextColor = Vault.InkSecondary,
                        ),
                    )
                }
            }
        },
        floatingActionButton = {
            // The tree has its own zoom buttons there; the More list has nothing to add.
            val fab: Triple<String, ImageVector, () -> Unit>? = when (Tab.entries[tab]) {
                Tab.Memories -> Triple("Add Photo", Icons.Filled.Add, onAddPhoto).takeIf { hasContent["memories"] == true }
                Tab.Stories -> Triple("Record a Story", Icons.Filled.Mic, onRecordStory).takeIf { hasContent["stories"] == true }
                Tab.Tree -> null
                Tab.More -> when (moreSection) {
                    MoreSection.People -> Triple("Add Person", Icons.Filled.Add, onAddPerson).takeIf { hasContent["people"] == true }
                    MoreSection.Recipes -> Triple("Add Recipe", Icons.Filled.Add, onAddRecipe).takeIf { hasContent["recipes"] == true }
                    MoreSection.Documents -> Triple("Upload Document", Icons.Filled.Add, onUploadDocument).takeIf { hasContent["documents"] == true }
                    null -> null
                }
            }
            if (fab != null) {
                ExtendedFloatingActionButton(
                    onClick = fab.third,
                    containerColor = Vault.Teal,
                    contentColor = Color.White,
                    icon = { Icon(fab.second, contentDescription = null) },
                    text = { Text(fab.first, style = MaterialTheme.typography.labelLarge) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = Vault.Cream,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (Tab.entries[tab]) {
                Tab.Memories -> MemoriesTab(familyName = state.family?.name, onAddPhoto = onAddPhoto, onOpenMemory = onOpenMemory, onHasContent = reportContent("memories"))
                Tab.Tree -> TreeTab(onOpenPerson = onOpenPerson, onAddRelative = onAddRelative, onAddPerson = onAddPerson)
                Tab.Stories -> StoriesTab(onOpenStory = onOpenStory, onRecord = onRecordStory, onImported = onImportedStory, onHasContent = reportContent("stories"))
                Tab.More -> when (moreSection) {
                    null -> MoreHub(
                        family = state.family,
                        userName = vm.userName,
                        unseenActivity = state.unseenActivity,
                        onSwitch = { showSwitch = true },
                        onPeople = { moreSectionName = MoreSection.People.name },
                        onRecipes = { moreSectionName = MoreSection.Recipes.name },
                        onDocuments = { moreSectionName = MoreSection.Documents.name },
                        onActivity = onOpenActivity,
                        onMembers = onOpenMembers,
                        onFamilySettings = onOpenFamilySettings,
                        onAccount = onOpenAccount,
                        onHelp = onOpenHelp,
                        onLogout = { vm.logout(onLoggedOut) },
                    )
                    MoreSection.People -> Column(Modifier.fillMaxSize()) {
                        BackToMore { moreSectionName = null }
                        Box(Modifier.weight(1f)) {
                            PeopleTab(familyName = state.family?.name, onOpenPerson = onOpenPerson, onAddPerson = onAddPerson, onHasContent = reportContent("people"))
                        }
                    }
                    MoreSection.Documents -> DocumentsHomeTab(
                        onOpenCategory = onOpenDocumentCategory,
                        onOpenDocument = onOpenDocument,
                        onUpload = onUploadDocument,
                        onHasContent = reportContent("documents"),
                        header = {
                            BackToMore { moreSectionName = null }
                            Column(Modifier.padding(horizontal = 20.dp)) {
                                Text("FAMILY RECORDS", style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted)
                                Text("Documents", style = MaterialTheme.typography.headlineSmall)
                            }
                        },
                    )
                    MoreSection.Recipes -> RecipeBookTab(
                        onOpenRecipe = onOpenRecipe,
                        onAddRecipe = onAddRecipe,
                        onHasContent = reportContent("recipes"),
                        header = {
                            BackToMore { moreSectionName = null }
                            Column(Modifier.padding(horizontal = 20.dp)) {
                                Text("FAMILY KITCHEN", style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted)
                                Text("Family Recipes", style = MaterialTheme.typography.headlineSmall)
                            }
                        },
                    )
                }
            }
        }
    }

    if (showSwitch) {
        SwitchFamilySheet(
            onDismiss = { showSwitch = false },
            onSwitched = { showSwitch = false; onSwitchedFamily() },
            onCreate = { showSwitch = false; onCreateFamily() },
            onJoin = { showSwitch = false; onJoinFamily() },
        )
    }

    if (showInvite) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val context = LocalContext.current
        val clipboard = LocalClipboardManager.current
        val scope = rememberCoroutineScope()
        ModalBottomSheet(onDismissRequest = { showInvite = false; vm.loadFamily() }, sheetState = sheetState, containerColor = Vault.Cream) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
                Text("Invite family", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Share this code with relatives. They enter it after creating their account.",
                    style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary,
                )
                Spacer(Modifier.height(20.dp))
                val invite = state.invite
                when {
                    state.inviteLoading -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Vault.Teal)
                    }
                    state.inviteError != null -> InfoNote(state.inviteError!!, tone = NoteTone.Error)
                    invite != null -> {
                        InviteCodeBox(invite.code) {
                            clipboard.setText(AnnotatedString(invite.code))
                            scope.launch { snackbar.showSnackbar("Code copied") }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Valid until ${formatDay(invite.expiresAt)}. A new code is made automatically after that.",
                            style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted,
                        )
                        Spacer(Modifier.height(20.dp))
                        PrimaryButton("Share Invite", onClick = { shareInvite(context, invite.code, invite.familyName) }, icon = Icons.Outlined.Share)
                    }
                }
            }
        }
    }
}

private fun formatDay(iso: String): String = runCatching {
    DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZoneId.systemDefault()).format(Instant.parse(iso))
}.getOrDefault(iso)

@Composable
private fun FamilyHeader(family: FamilyDto?, userName: String, onSearch: () -> Unit, onAccount: () -> Unit, onInvite: () -> Unit, onLogout: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(Modifier.background(Vault.Cream).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (family?.hasCover == true) {
                PersonAvatar(family.name, ApiUrls.familyCover(family.id, family.updatedAt), size = 48.dp, ring = Vault.Teal.copy(alpha = 0.25f))
            } else {
                Box(Modifier.size(48.dp).clip(CircleShape).background(Vault.Parchment), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Park, contentDescription = null, tint = Vault.Teal)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(family?.name ?: "Family Vault", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (family != null) {
                    val members = if (family.memberCount == 1) "1 member" else "${family.memberCount} members"
                    Text("$members • Private", style = MaterialTheme.typography.labelSmall, color = Vault.InkSecondary)
                }
            }
            IconButton(onClick = onSearch, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Search, contentDescription = "Search the family archive", tint = Vault.Teal)
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                    PersonAvatar(userName.ifBlank { "You" }, photoUrl = null, size = 38.dp)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = Color.White) {
                    Text(
                        userName, style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    DropdownMenuItem(
                        text = { Text("My account", style = MaterialTheme.typography.bodyMedium) },
                        leadingIcon = { Icon(Icons.Outlined.ManageAccounts, contentDescription = null, tint = Vault.Teal) },
                        onClick = { menuOpen = false; onAccount() },
                        modifier = Modifier.height(52.dp),
                    )
                    DropdownMenuItem(
                        text = { Text("Invite family", style = MaterialTheme.typography.bodyMedium) },
                        leadingIcon = { Icon(Icons.Outlined.PersonAdd, contentDescription = null, tint = Vault.Teal) },
                        onClick = { menuOpen = false; onInvite() },
                        modifier = Modifier.height(52.dp),
                    )
                    DropdownMenuItem(
                        text = { Text("Log out", style = MaterialTheme.typography.bodyMedium) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = Vault.InkSecondary) },
                        onClick = { menuOpen = false; onLogout() },
                        modifier = Modifier.height(52.dp),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Vault.BorderLight))
    }
}

@Composable
private fun BackToMore(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.padding(start = 4.dp).height(48.dp)) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Vault.Teal, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text("More", style = MaterialTheme.typography.labelMedium, color = Vault.Teal)
    }
}

@Composable
private fun MoreHub(
    family: FamilyDto?,
    userName: String,
    unseenActivity: Int,
    onSwitch: () -> Unit,
    onPeople: () -> Unit,
    onRecipes: () -> Unit,
    onDocuments: () -> Unit,
    onActivity: () -> Unit,
    onMembers: () -> Unit,
    onFamilySettings: () -> Unit,
    onAccount: () -> Unit,
    onHelp: () -> Unit,
    onLogout: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // ---- The family you're in, and switching to another
        Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFFEFE6DC), border = BorderStroke(1.dp, Color(0xFFDFCFC2)), modifier = Modifier.fillMaxWidth()) {
            Column {
                Box(Modifier.fillMaxWidth().height(96.dp).background(Vault.TealSoft)) {
                    if (family?.hasCover == true) {
                        coil.compose.AsyncImage(
                            ApiUrls.familyCover(family.id, family.updatedAt), null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Outlined.Park, null, tint = Vault.Teal.copy(alpha = 0.5f), modifier = Modifier.size(44.dp).align(Alignment.Center))
                    }
                }
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(family?.name ?: "Your family", style = MaterialTheme.typography.titleMedium, color = Vault.TealDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (family != null) {
                            Text(
                                listOfNotNull("${family.memberCount} ${if (family.memberCount == 1) "member" else "members"}", family.origin).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(onClick = onSwitch, shape = RoundedCornerShape(14.dp), color = Color.White, border = BorderStroke(1.dp, Color(0xFFD5C6B7))) {
                        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.SwapHoriz, null, tint = Vault.Teal, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Switch", style = MaterialTheme.typography.labelMedium, color = Vault.TealDark)
                        }
                    }
                }
            }
        }

        HubLabel("Archive")
        MoreGroup {
            HubRow(Icons.Outlined.Groups, "People", "Everyone in your family tree", onPeople)
            HubRow(Icons.AutoMirrored.Outlined.MenuBook, "Family Recipes", "Dishes passed down through the family", onRecipes)
            HubRow(Icons.Outlined.FolderShared, "Documents", "Certificates, deeds and family records", onDocuments)
            HubRow(Icons.Outlined.History, "Activity", if (unseenActivity > 0) "What others added since you last looked" else "Recent additions and changes", onActivity, badge = if (unseenActivity > 0) "$unseenActivity new" else null, last = true)
        }

        HubLabel("Family")
        MoreGroup {
            HubRow(Icons.Outlined.PersonAdd, "Members & invite code", family?.let { "${it.memberCount} ${if (it.memberCount == 1) "member" else "members"} · invite relatives" } ?: "Invite relatives", onMembers)
            HubRow(Icons.Outlined.Settings, "Family settings", "Name, cover photo, download a copy", onFamilySettings, last = true)
        }

        HubLabel("You")
        MoreGroup {
            HubRow(Icons.Outlined.ManageAccounts, "My account", userName.ifBlank { "Name, password, devices" }, onAccount)
            HubRow(Icons.AutoMirrored.Outlined.HelpOutline, "Help & about", "Who can see and change what", onHelp, last = true)
        }

        Surface(onClick = onLogout, shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Color(0xFFF0D5D0)), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = Color(0xFFB91C1C))
                Spacer(Modifier.width(8.dp))
                Text("Log out", style = MaterialTheme.typography.labelLarge, color = Color(0xFFB91C1C))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HubLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
}

@Composable
private fun MoreGroup(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth()) {
        Column { content() }
    }
}

@Composable
private fun HubRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, badge: String? = null, last: Boolean = false) {
    Surface(onClick = onClick, color = Color.Transparent) {
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Vault.TealSoft), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Vault.Teal) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        badge?.let {
                            Spacer(Modifier.width(8.dp))
                            Text(it, style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(50)).background(Vault.Terracotta).padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Filled.ChevronRight, null, tint = Vault.InkMuted)
            }
            if (!last) Box(Modifier.fillMaxWidth().padding(start = 72.dp).height(1.dp).background(Vault.BorderLight))
        }
    }
}
