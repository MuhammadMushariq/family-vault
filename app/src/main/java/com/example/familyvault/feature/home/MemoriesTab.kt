package com.example.familyvault.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.familyvault.core.network.ApiUrls
import com.example.familyvault.core.network.MemoryDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.MemoryRepository
import com.example.familyvault.data.ProfileRepository
import com.example.familyvault.ui.components.MessageState
import com.example.familyvault.ui.components.PersonAvatar
import com.example.familyvault.ui.theme.Vault
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MemoriesState(
    val items: List<MemoryDto> = emptyList(),
    val total: Int = 0,
    val nextCursor: String? = null,
    val loading: Boolean = true,     // first load
    val refreshing: Boolean = false, // pull to refresh
    val loadingMore: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class MemoriesViewModel @Inject constructor(
    private val memories: MemoryRepository,
    profiles: ProfileRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(MemoriesState())
    val state = _state.asStateFlow()
    private var loadJob: Job? = null

    init {
        refresh(initial = true)
        // Reload when a photo is added or a tagged person's name changes.
        viewModelScope.launch { merge(memories.changes, profiles.changes).collect { refresh() } }
    }

    fun refresh(initial: Boolean = false) {
        loadJob?.cancel()
        _state.update { it.copy(loading = initial && it.items.isEmpty(), refreshing = !initial, error = null) }
        loadJob = viewModelScope.launch {
            memories.page(cursor = null)
                .onSuccess { page ->
                    _state.update { it.copy(items = page.items, total = page.total ?: page.items.size, nextCursor = page.nextCursor) }
                }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            _state.update { it.copy(loading = false, refreshing = false) }
        }
    }

    fun loadMore() {
        val s = _state.value
        val cursor = s.nextCursor ?: return
        if (s.loadingMore || s.loading || s.refreshing) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            memories.page(cursor)
                .onSuccess { page ->
                    _state.update { st ->
                        st.copy(items = (st.items + page.items).distinctBy { it.id }, nextCursor = page.nextCursor)
                    }
                }
            _state.update { it.copy(loadingMore = false) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoriesTab(familyName: String?, onAddPhoto: () -> Unit, onOpenMemory: (String) -> Unit, onHasContent: (Boolean) -> Unit = {}, vm: MemoriesViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    // The floating "Add Photo" button only shows once there is at least one photo;
    // until then the empty screen has its own big button.
    val hasContent = state.total > 0 || state.items.isNotEmpty()
    LaunchedEffect(hasContent) { onHasContent(hasContent) }
    val grid = rememberLazyGridState()

    // Load the next page when the user nears the end of the grid.
    val nearEnd by remember {
        derivedStateOf {
            val last = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= grid.layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, state.items.size) { if (nearEnd) vm.loadMore() }

    when {
        state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Vault.Teal) }
        state.error != null && state.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MessageState(
                title = "Couldn't load memories", message = state.error!!, icon = Icons.Outlined.CloudOff,
                actionText = "Try again", onAction = { vm.refresh() },
            )
        }
        state.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MessageState(
                title = "No memories yet",
                message = "Upload your first family photo or wedding keepsake to start this archive.",
                icon = Icons.Outlined.AddPhotoAlternate,
                actionText = "Add Photo", onAction = onAddPhoto,
            )
        }
        else -> PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = { vm.refresh() }, modifier = Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = grid,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Recent Memories", style = MaterialTheme.typography.titleLarge)
                            Text("Photos preserved across generations", style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary)
                        }
                        Text(
                            if (state.total == 1) "1 item" else "${state.total} items",
                            style = MaterialTheme.typography.labelSmall, color = Vault.Teal,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Vault.Parchment)
                                .border(1.dp, Vault.Border, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                items(state.items, key = { it.id }) { m -> MemoryCard(m, onClick = { onOpenMemory(m.id) }) }
                if (state.loadingMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Vault.Teal, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
        }
    }

}

@Composable
private fun MemoryCard(m: MemoryDto, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Vault.Border),
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(10.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Vault.Parchment)) {
                SubcomposeAsyncImage(
                    model = ApiUrls.memoryImage(m.id),
                    contentDescription = m.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = { Box(Modifier.fillMaxSize().background(Vault.Parchment)) },
                )
                PartialDate.year(m.takenDate)?.let { year ->
                    Text(
                        year.toString(), style = MaterialTheme.typography.labelSmall, color = Color.White,
                        modifier = Modifier.padding(8.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                if (m.visibility != "FAMILY") {
                    Row(
                        Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.92f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = Vault.Teal, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (m.visibility == "ONLY_ME") "Only me" else "Selected", style = MaterialTheme.typography.labelSmall, color = Vault.Ink)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(m.title, style = MaterialTheme.typography.titleSmall.copy(fontFamily = com.example.familyvault.ui.theme.Fraunces), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(24.dp)) {
                if (m.tagged.isNotEmpty()) {
                    Box(Modifier.width((20 + 14 * (m.tagged.take(3).size - 1)).dp)) {
                        m.tagged.take(3).forEachIndexed { i, p ->
                            PersonAvatar(
                                p.fullName, if (p.hasPhoto) ApiUrls.profilePhoto(p.id) else null, size = 22.dp,
                                modifier = Modifier.offset(x = (14 * i).dp).border(2.dp, Color.White, CircleShape),
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("${m.tagged.size} tagged", style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted)
                } else {
                    Text(
                        if (m.isMine) "Added by you" else "Added by ${m.addedBy.displayName}",
                        style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Full-screen photo view, opened from Memory Detail. */
@Composable
fun PhotoViewer(m: MemoryDto, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = ApiUrls.memoryImage(m.id), contentDescription = m.title, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.statusBarsPadding().padding(12.dp).size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
            ) { Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White) }
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f)).padding(20.dp),
            ) {
                Text(m.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                val sub = listOfNotNull(
                    PartialDate.display(m.takenDate),
                    if (m.isMine) "Added by you" else "Added by ${m.addedBy.displayName}",
                ).joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                m.description?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
