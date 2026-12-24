package com.example.familyvault.feature.tree

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonPin
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.ProfileDto
import com.example.familyvault.core.network.TreeDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.ProfileRepository
import com.example.familyvault.data.Relation
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.components.Pill
import com.example.familyvault.ui.theme.Fraunces
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

// ------------------------------------------------------------------ State

data class TreeState(
    val loading: Boolean = true,
    val error: String? = null,
    val people: Map<String, ProfileDto> = emptyMap(),
    val parentCount: Map<String, Int> = emptyMap(),
    val layout: TreeLayout.Result? = null,
)

@HiltViewModel
class TreeViewModel @Inject constructor(private val profiles: ProfileRepository) : ViewModel() {
    private val _state = MutableStateFlow(TreeState())
    val state = _state.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()

    init {
        load()
        viewModelScope.launch { profiles.changes.collect { load() } }
    }

    fun load() = viewModelScope.launch {
        if (_state.value.layout == null) _state.update { it.copy(loading = true, error = null) }
        profiles.tree()
            .onSuccess { tree -> _state.value = withContext(Dispatchers.Default) { build(tree) } }
            .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
    }

    private fun build(tree: TreeDto): TreeState {
        val layout = TreeLayout.compute(
            people = tree.people.map { TreeLayout.Person(it.id, it.birthDate.orEmpty()) },
            links = tree.relationships.map {
                TreeLayout.Link(if (it.type == "SPOUSE") TreeLayout.LinkType.SPOUSE else TreeLayout.LinkType.PARENT, it.fromId, it.toId)
            },
        )
        val parentCount = tree.relationships.filter { it.type == "PARENT" }.groupingBy { it.toId }.eachCount()
        return TreeState(loading = false, people = tree.people.associateBy { it.id }, parentCount = parentCount, layout = layout)
    }

    fun setIsMe(id: String, isMe: Boolean) = viewModelScope.launch {
        profiles.setIsMe(id, isMe)
            .onSuccess { _messages.emit(if (isMe) "Done — you're marked in the tree." else "Removed. This person is no longer linked to you.") }
            .onFailure { e -> _messages.emit(e.message ?: "Something went wrong.") }
    }
}

// ------------------------------------------------------------------ Tab

private const val MIN_SCALE = 0.35f
private const val MAX_SCALE = 1.8f

@Composable
fun TreeTab(
    onOpenPerson: (String) -> Unit,
    onAddRelative: (profileId: String, relation: Relation) -> Unit,
    onAddPerson: () -> Unit,
    vm: TreeViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Box(Modifier.fillMaxSize()) {
        val layout = s.layout
        when {
            s.loading && layout == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
            s.error != null && layout == null -> MessageState(
                "Couldn't load the tree", s.error!!, icon = Icons.Outlined.CloudOff,
                actionText = "Try again", onAction = { vm.load() }, modifier = Modifier.fillMaxSize(),
            )
            layout == null || s.people.isEmpty() -> MessageState(
                title = "Start your family tree",
                message = "Add the first person — yourself, a parent or a grandparent. Then connect relatives from there.",
                icon = Icons.Outlined.Park, actionText = "Add Person", onAction = onAddPerson,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Column(Modifier.fillMaxSize()) {
                TreeHeader(generations = layout.cards.values.map { it.y }.distinct().size, people = layout.cards.size)
                if (layout.unconnected.isNotEmpty()) {
                    UnconnectedStrip(layout.unconnected.mapNotNull { s.people[it] }, onTap = { selected = it })
                }
                if (layout.cards.isEmpty()) {
                    MessageState(
                        title = "Connect your family",
                        message = "Tap someone above, then add their parent, child or husband/wife to start drawing the tree.",
                        icon = Icons.Outlined.Park, modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    TreeCanvas(layout, s.people, onTapPerson = { selected = it })
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    val id = selected
    val person = id?.let { s.people[it] }
    if (person != null) {
        PersonActionSheet(
            person = person,
            parentCount = s.parentCount[person.id] ?: 0,
            onDismiss = { selected = null },
            onViewProfile = { selected = null; onOpenPerson(person.id) },
            onAdd = { relation -> selected = null; onAddRelative(person.id, relation) },
            onSetIsMe = { isMe -> selected = null; vm.setIsMe(person.id, isMe) },
        )
    }
}

@Composable
private fun TreeHeader(generations: Int, people: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Family Tree", style = MaterialTheme.typography.headlineSmall)
            Text(
                "$people ${if (people == 1) "person" else "people"} · $generations ${if (generations == 1) "generation" else "generations"}",
                style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary,
            )
        }
        Text("Tap a person to add relatives", style = MaterialTheme.typography.labelSmall, color = Vault.Teal, textAlign = TextAlign.End, modifier = Modifier.width(130.dp))
    }
}

@Composable
private fun UnconnectedStrip(people: List<ProfileDto>, onTap: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Vault.Parchment).padding(vertical = 10.dp)) {
        Text(
            "Not connected yet (${people.size}) — tap to connect",
            style = MaterialTheme.typography.labelSmall, color = Vault.InkSecondary, modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(people, key = { it.id }) { p ->
                Surface(onClick = { onTap(p.id) }, shape = RoundedCornerShape(50), color = Color.White, border = BorderStroke(1.dp, Vault.Border)) {
                    Row(Modifier.heightIn(min = 48.dp).padding(start = 6.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        PersonAvatar(p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null, size = 36.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(p.fullName, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Pan & zoom canvas

@Composable
private fun TreeCanvas(layout: TreeLayout.Result, people: Map<String, ProfileDto>, onTapPerson: (String) -> Unit) {
    val density = LocalDensity.current
    val me = people.values.firstOrNull { it.isYou }?.id?.takeIf { it in layout.cards }

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(Vault.Cream)) {
        val viewW = with(density) { maxWidth.toPx() }
        val viewH = with(density) { maxHeight.toPx() }
        val treeW = with(density) { layout.width.dp.toPx() }
        val treeH = with(density) { layout.height.dp.toPx() }

        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        var initialised by remember { mutableStateOf(false) }

        fun centerOn(xDp: Float, yDp: Float, s: Float = scale) {
            val x = with(density) { xDp.dp.toPx() }
            val y = with(density) { yDp.dp.toPx() }
            offset = Offset(viewW / 2 - x * s, viewH / 2 - y * s)
        }
        fun zoomBy(factor: Float, focus: Offset = Offset(viewW / 2, viewH / 2)) {
            val newScale = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
            offset = (offset - focus) * (newScale / scale) + focus
            scale = newScale
        }

        // First show: fit the tree's width (not too small to read), and start on "you" if known.
        LaunchedEffect(layout) {
            if (initialised) return@LaunchedEffect
            initialised = true
            scale = (viewW / treeW).coerceIn(0.6f, 1f)
            val myCard = me?.let { layout.cards[it] }
            if (myCard != null) centerOn(myCard.centerX, myCard.centerY)
            else offset = Offset(if (treeW * scale < viewW) (viewW - treeW * scale) / 2 else 0f, 0f) // centre narrow trees
        }

        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                    offset = (offset - centroid) * (newScale / scale) + centroid + pan
                    scale = newScale
                }
            },
        ) {
            Box(
                Modifier
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .requiredSize(layout.width.dp, layout.height.dp)
                    .graphicsLayer {
                        scaleX = scale; scaleY = scale
                        translationX = offset.x; translationY = offset.y
                        transformOrigin = TransformOrigin(0f, 0f)
                    },
            ) {
                // Lines first, cards on top.
                Canvas(Modifier.requiredSize(layout.width.dp, layout.height.dp)) {
                    val stroke = 2.5.dp.toPx()
                    for (l in layout.lines) {
                        drawLine(
                            color = if (l.couple) Vault.Terracotta else Vault.Teal.copy(alpha = 0.75f),
                            start = Offset(l.x1.dp.toPx(), l.y1.dp.toPx()),
                            end = Offset(l.x2.dp.toPx(), l.y2.dp.toPx()),
                            strokeWidth = stroke,
                        )
                    }
                }
                for (card in layout.cards.values) {
                    val p = people[card.id] ?: continue
                    TreeCard(p, Modifier.offset(card.x.dp, card.y.dp), onClick = { onTapPerson(p.id) })
                }
            }
        }

        // Zoom controls
        Column(Modifier.align(Alignment.BottomEnd).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundControl(Icons.Filled.Add, "Zoom in") { zoomBy(1.25f) }
            RoundControl(Icons.Filled.Remove, "Zoom out") { zoomBy(0.8f) }
            if (me != null) {
                RoundControl(Icons.Filled.MyLocation, "Show me in the tree", filled = true) {
                    layout.cards[me]?.let { centerOn(it.centerX, it.centerY) }
                }
            }
        }
    }
}

@Composable
private fun RoundControl(icon: ImageVector, label: String, filled: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = CircleShape, shadowElevation = 4.dp,
        color = if (filled) Vault.Teal else Color.White, border = if (filled) null else BorderStroke(1.dp, Vault.Border),
        modifier = Modifier.size(52.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = if (filled) Color.White else Vault.Teal)
        }
    }
}

@Composable
private fun TreeCard(p: ProfileDto, modifier: Modifier, onClick: () -> Unit) {
    val bg = when { p.isYou -> Vault.Teal; p.isDeceased -> Color(0xFFFAF8F5); else -> Color.White }
    val fg = if (p.isYou) Color.White else Vault.Ink
    val sub = if (p.isYou) Color.White.copy(alpha = 0.8f) else Vault.InkSecondary
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(if (p.isYou) 0.dp else 1.dp, if (p.isDeceased) Vault.Border else Vault.Border),
        shadowElevation = 2.dp,
        modifier = modifier.size(TreeLayout.CARD_W.dp, TreeLayout.CARD_H.dp),
    ) {
        Box {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PersonAvatar(
                    p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id, p.updatedAt) else null, size = 56.dp,
                    ring = if (p.isYou) Color.White else if (p.isDeceased) Vault.Border else Vault.Teal.copy(alpha = 0.6f),
                    modifier = if (p.isDeceased) Modifier.graphicsLayer { alpha = 0.85f } else Modifier,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    p.fullName, color = fg, fontFamily = Fraunces, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                PartialDate.lifeSpan(p.birthDate, p.deathDate, p.isDeceased)
                    ?.replace(Regex(" \\(Age \\d+\\)"), "") // keep cards short
                    ?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = sub, maxLines = 1) }
            }
            if (p.isYou) {
                Text(
                    "YOU", style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp).clip(RoundedCornerShape(50)).background(Vault.Terracotta)
                        .padding(horizontal = 8.dp, vertical = 1.dp),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Person action sheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonActionSheet(
    person: ProfileDto,
    parentCount: Int,
    onDismiss: () -> Unit,
    onViewProfile: () -> Unit,
    onAdd: (Relation) -> Unit,
    onSetIsMe: (Boolean) -> Unit,
) {
    val first = person.fullName.trim().split(" ").first()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Vault.Cream) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonAvatar(person.fullName, if (person.hasPhoto) ApiUrls.profilePhoto(person.id, person.updatedAt) else null, size = 60.dp, ring = Vault.Teal)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(person.fullName, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (person.isYou) { Spacer(Modifier.width(8.dp)); Pill("You", bg = Vault.Terracotta, fg = Color.White, border = null) }
                    }
                    PartialDate.lifeSpan(person.birthDate, person.deathDate, person.isDeceased)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetAction(Icons.Outlined.Person, "View profile", "Life story, photos and family", highlight = true, onClick = onViewProfile)
                SheetAction(
                    Icons.Outlined.ArrowUpward, "Add parent",
                    if (parentCount >= 2) "$first already has two parents" else "Father or mother of $first",
                    enabled = parentCount < 2,
                ) { onAdd(Relation.PARENT) }
                SheetAction(Icons.Outlined.Favorite, "Add husband or wife", "Connect $first's spouse") { onAdd(Relation.SPOUSE) }
                SheetAction(Icons.Outlined.ArrowDownward, "Add child", "Son or daughter of $first") { onAdd(Relation.CHILD) }
                SheetAction(
                    Icons.Outlined.SwapHoriz, "Add brother or sister",
                    if (parentCount == 0) "Add a parent first — siblings connect through their parents" else "Shares $first's parents",
                    enabled = parentCount > 0,
                ) { onAdd(Relation.SIBLING) }
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Vault.Border)
            Spacer(Modifier.height(12.dp))
            when {
                person.isYou -> SheetAction(Icons.Outlined.PersonPin, "This isn't me", "Unlink this person from your account") { onSetIsMe(false) }
                person.isClaimed -> SheetAction(Icons.Outlined.PersonPin, "This is me", "Another family member is linked to this person", enabled = false) {}
                else -> SheetAction(Icons.Outlined.PersonPin, "This is me", "Mark yourself in the tree") { onSetIsMe(true) }
            }
        }
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = if (highlight) Vault.TealSoft else Color.White,
        border = BorderStroke(1.dp, if (highlight) Vault.TealSoftBorder else Vault.Border),
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (highlight) Vault.Teal else Vault.Parchment),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = if (highlight) Color.White else if (enabled) Vault.Teal else Vault.InkMuted, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = if (enabled) Vault.Ink else Vault.InkMuted)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (enabled) Vault.InkSecondary else Vault.InkMuted)
            }
            if (enabled) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Vault.InkMuted)
        }
    }
}
