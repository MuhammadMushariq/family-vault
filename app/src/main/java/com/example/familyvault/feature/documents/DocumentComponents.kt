package com.example.familyvault.feature.documents

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.familyvault.core.network.DocumentDto
import com.example.familyvault.core.util.PartialDate
import com.example.familyvault.data.DocumentCategory
import com.example.familyvault.data.ExpiryDate
import com.example.familyvault.data.FileKind
import com.example.familyvault.data.Visibility
import com.example.familyvault.data.formatBytes
import com.example.familyvault.ui.theme.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// ------------------------------------------------------------------ Categories

data class CategoryStyle(val icon: ImageVector, val tint: Color, val background: Color)

fun categoryStyle(c: DocumentCategory): CategoryStyle = when (c) {
    DocumentCategory.IDENTITY -> CategoryStyle(Icons.Outlined.Badge, Vault.Teal, Color(0xFFEBF3EF))
    DocumentCategory.EDUCATION -> CategoryStyle(Icons.Outlined.School, Vault.Terracotta, Color(0xFFF5ECE1))
    DocumentCategory.PROPERTY -> CategoryStyle(Icons.Outlined.HomeWork, Color(0xFF2C5282), Color(0xFFEBF0F5))
    DocumentCategory.MARRIAGE -> CategoryStyle(Icons.Outlined.FavoriteBorder, Color(0xFFB83A3A), Color(0xFFFDF0ED))
    DocumentCategory.MEDICAL -> CategoryStyle(Icons.Outlined.MedicalServices, Color(0xFF1E663B), Color(0xFFEEF7F0))
    DocumentCategory.FINANCIAL -> CategoryStyle(Icons.Outlined.AccountBalance, Color(0xFF744210), Color(0xFFF7F4EB))
    DocumentCategory.OTHER -> CategoryStyle(Icons.Outlined.FolderOpen, Vault.InkSecondary, Vault.Parchment)
}

@Composable
fun CategoryIcon(c: DocumentCategory, size: Dp = 44.dp) {
    val st = categoryStyle(c)
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(st.background), contentAlignment = Alignment.Center) {
        Icon(st.icon, null, tint = st.tint, modifier = Modifier.size(size * 0.5f))
    }
}

// ------------------------------------------------------------------ File type badge

private data class KindStyle(val icon: ImageVector, val tint: Color, val background: Color, val border: Color)

private fun kindStyle(k: FileKind) = when (k) {
    FileKind.PDF -> KindStyle(Icons.Outlined.PictureAsPdf, Color(0xFFB42318), Color(0xFFFEF3F2), Color(0xFFFECDCA))
    FileKind.IMAGE -> KindStyle(Icons.Outlined.Image, Color(0xFF1E663B), Color(0xFFEEF7F0), Color(0xFFBFE4C9))
    FileKind.WORD -> KindStyle(Icons.Outlined.Description, Color(0xFF1D4ED8), Color(0xFFEFF4FF), Color(0xFFC7D7FE))
    FileKind.EXCEL -> KindStyle(Icons.Outlined.TableChart, Color(0xFF166534), Color(0xFFECFDF3), Color(0xFFABEFC6))
    FileKind.OTHER -> KindStyle(Icons.Outlined.Description, Vault.InkSecondary, Vault.Parchment, Vault.Border)
}

/** The coloured tile showing a file's type ("PDF", "Photo", "Word"…). */
@Composable
fun FileTile(mime: String, modifier: Modifier = Modifier, width: Dp = 48.dp, height: Dp = 56.dp) {
    val k = FileKind.of(mime)
    val st = kindStyle(k)
    Column(
        modifier.width(width).height(height).clip(RoundedCornerShape(10.dp)).background(st.background).border(1.dp, st.border, RoundedCornerShape(10.dp)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(st.icon, null, tint = st.tint, modifier = Modifier.size(22.dp))
        Text(k.badge.uppercase(), style = MaterialTheme.typography.labelSmall, color = st.tint, maxLines = 1)
    }
}

// ------------------------------------------------------------------ Privacy badge

data class VisibilityStyle(val text: Color, val background: Color, val border: Color)

fun visibilityStyle(v: Visibility) = when (v) {
    Visibility.ONLY_ME -> VisibilityStyle(Color(0xFF8F221B), Color(0xFFFDF1F0), Color(0xFFF2C7C4))
    Visibility.SELECTED -> VisibilityStyle(Color(0xFF8A5600), Color(0xFFFFF8E6), Color(0xFFFFE29A))
    Visibility.FAMILY -> VisibilityStyle(Color(0xFF1E663B), Color(0xFFEEF7F0), Color(0xFFBFE4C9))
}

fun visibilityIconFor(v: Visibility): ImageVector = when (v) {
    Visibility.ONLY_ME -> Icons.Outlined.Lock
    Visibility.SELECTED -> Icons.Outlined.People
    Visibility.FAMILY -> Icons.Outlined.Groups
}

@Composable
fun VisibilityBadge(v: Visibility, sharedWith: Int? = null) {
    val st = visibilityStyle(v)
    val label = when {
        v == Visibility.SELECTED && sharedWith != null -> "Selected ($sharedWith)"
        else -> v.label
    }
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(st.background).border(1.dp, st.border, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(visibilityIconFor(v), null, tint = st.text, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = st.text, maxLines = 1)
    }
}

@Composable
fun ExpiryBadge(expiry: String?) {
    val status = ExpiryDate.status(expiry) ?: return
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFF4E5)).border(1.dp, Color(0xFFF5C27A), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.WarningAmber, null, tint = Color(0xFF9A4A00), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(status.text, style = MaterialTheme.typography.labelSmall, color = Color(0xFF9A4A00), maxLines = 1)
    }
}

// ------------------------------------------------------------------ List row

/** A document in a list: file type, title, who it's about, date, and who can see it. */
@Composable
fun DocumentRow(d: DocumentDto, onClick: () -> Unit, showCategory: Boolean = true) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                FileTile(d.mimeType)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val meta = listOfNotNull(
                        d.person?.fullName,
                        if (showCategory) DocumentCategory.from(d.category).label else null,
                        PartialDate.display(d.documentDate),
                    ).joinToString(" · ")
                    if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
                Icon(Icons.Filled.ChevronRight, null, tint = Vault.InkMuted, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VisibilityBadge(Visibility.fromApi(d.visibility), d.sharedWithCount)
                ExpiryBadge(d.expiryDate)
                Spacer(Modifier.weight(1f))
                Text(formatBytes(d.sizeBytes), style = MaterialTheme.typography.labelSmall, color = Vault.InkMuted)
            }
        }
    }
}

// ------------------------------------------------------------------ PDF pages

/** Number of pages in a PDF, or null if Android can't read it (e.g. password-protected). */
suspend fun pdfPageCount(file: File): Int? = withContext(Dispatchers.IO) {
    runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { it.pageCount } }
    }.getOrNull()
}

/** Draws one PDF page at the given pixel width (Android's built-in PDF renderer; no extra library). */
suspend fun renderPdfPage(file: File, index: Int, widthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                r.openPage(index).use { page ->
                    val w = widthPx.coerceIn(200, 2400)
                    val h = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }.getOrNull()
}

@Composable
fun PdfPageImage(file: File, index: Int, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.FillWidth) {
    BoxWithConstraints(modifier) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx().toInt() }
        val bmp by produceState<Bitmap?>(null, file, index, widthPx) { value = renderPdfPage(file, index, widthPx * 2) }
        val b = bmp
        if (b == null) {
            Box(Modifier.fillMaxWidth().heightIn(min = 160.dp).background(Color.White), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Vault.Teal, modifier = Modifier.size(28.dp))
            }
        } else {
            Image(b.asImageBitmap(), contentDescription = "Page ${index + 1}", contentScale = contentScale, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Pinch to zoom, drag to move, double-tap to zoom in/out. Resets when [resetKey] changes (e.g. next page). */
@Composable
fun Zoomable(resetKey: Any?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(resetKey) { scale = 1f; offset = Offset.Zero }
    Box(
        modifier
            .pointerInput(resetKey) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    offset = if (scale == 1f) Offset.Zero else offset + pan
                }
            }
            .pointerInput(resetKey) {
                detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f })
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y), contentAlignment = Alignment.Center) {
            content()
        }
    }
}
