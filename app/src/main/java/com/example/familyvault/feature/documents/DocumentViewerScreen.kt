package com.example.familyvault.feature.documents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import com.example.familyvault.core.network.DocumentDto
import com.example.familyvault.data.DocumentRepository
import com.example.familyvault.data.FileKind
import com.example.familyvault.navigation.DocumentViewerRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class ViewerState(
    val doc: DocumentDto? = null,
    val version: Int = 1,
    val mime: String = "",
    val file: File? = null,
    val progress: Float = 0f,
    val pageCount: Int = 0,
    val page: Int = 0,
    val error: String? = null,
)

@HiltViewModel
class DocumentViewerViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val docs: DocumentRepository,
) : ViewModel() {
    private val route = savedState.toRoute<DocumentViewerRoute>()
    private val _state = MutableStateFlow(ViewerState())
    val state = _state.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(error = null) }
        val d = docs.get(route.documentId).getOrElse { e -> _state.update { it.copy(error = e.message) }; return@launch }
        val v = route.version ?: d.version
        val mime = d.versions.firstOrNull { it.version == v }?.mimeType ?: d.mimeType
        _state.update { it.copy(doc = d, version = v, mime = mime) }
        if (FileKind.of(mime) == FileKind.PDF) {
            docs.localFile(d, v) { p -> _state.update { it.copy(progress = p) } }
                .onSuccess { f ->
                    val n = pdfPageCount(f)
                    if (n == null || n == 0) _state.update { it.copy(error = "This PDF can't be shown here. Use “Open” on the document page to view it in another app.") }
                    else _state.update { it.copy(file = f, pageCount = n) }
                }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
        }
    }

    fun next() = _state.update { it.copy(page = (it.page + 1).coerceAtMost(it.pageCount - 1)) }
    fun previous() = _state.update { it.copy(page = (it.page - 1).coerceAtLeast(0)) }
}

/** Full-screen view: photos with pinch-zoom, PDFs one page at a time with big Previous/Next buttons. */
@Composable
fun DocumentViewerScreen(onClose: () -> Unit, vm: DocumentViewerViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Color(0xFF151413))) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
                Icon(Icons.Filled.Close, "Close", tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.doc?.title.orEmpty(), style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (s.doc != null && s.version != s.doc?.version) Text("Earlier version ${s.version}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val d = s.doc
            when {
                s.error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    Text(s.error!!, style = MaterialTheme.typography.bodyMedium, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { vm.load() }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black), modifier = Modifier.height(52.dp)) {
                        Text("Try again", style = MaterialTheme.typography.labelLarge)
                    }
                }
                d == null -> CircularProgressIndicator(color = Color.White)
                FileKind.of(s.mime) == FileKind.IMAGE -> Zoomable(resetKey = d.id, modifier = Modifier.fillMaxSize()) {
                    AsyncImage(model = ApiUrls.documentFile(d.id, s.version), contentDescription = d.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
                FileKind.of(s.mime) == FileKind.PDF -> {
                    val f = s.file
                    if (f == null) {
                        Column(Modifier.padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Loading document…", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(progress = { s.progress }, color = Color.White, trackColor = Color.White.copy(alpha = 0.2f), modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)))
                        }
                    } else {
                        Zoomable(resetKey = s.page, modifier = Modifier.fillMaxSize()) {
                            PdfPageImage(f, s.page, Modifier.fillMaxWidth().padding(12.dp), contentScale = ContentScale.Fit)
                        }
                    }
                }
                else -> Text("This file type opens in another app. Use “Open” on the document page.", style = MaterialTheme.typography.bodyMedium, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp))
            }
        }

        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
            Text(
                if (s.pageCount > 1) "Page ${s.page + 1} of ${s.pageCount} · pinch to zoom" else "Pinch or double-tap to zoom",
                style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            if (s.pageCount > 1) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = vm::previous, enabled = s.page > 0, shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.15f), contentColor = Color.White),
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Previous", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = vm::next, enabled = s.page < s.pageCount - 1, shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) {
                        Text("Next page", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
                    }
                }
            }
        }
    }
}
