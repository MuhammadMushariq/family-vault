package com.example.familyvault.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.familyvault.ui.theme.Fraunces
import com.example.familyvault.ui.theme.Vault
import kotlin.math.absoluteValue

// ---------------------------------------------------------------- Buttons

/** Full-width 56dp primary button with a built-in loading state. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    loadingText: String? = null,
    icon: ImageVector? = null,
    containerColor: Color = Vault.Teal,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            disabledContainerColor = containerColor.copy(alpha = if (loading) 0.85f else 0.4f),
            disabledContentColor = Color.White,
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.5.dp)
            Spacer(Modifier.width(12.dp))
            Text(loadingText ?: text, style = MaterialTheme.typography.labelLarge)
        } else {
            Text(text, style = MaterialTheme.typography.labelLarge)
            if (icon != null) {
                Spacer(Modifier.width(8.dp))
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Vault.Border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Vault.Ink),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Vault.Teal, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

// ---------------------------------------------------------------- Text fields

/**
 * Text field with the label above it (easier to read than floating labels),
 * an optional "Required"/"Optional" tag, and inline error text below.
 */
@Composable
fun VaultTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    error: String? = null,
    helper: String? = null,
    tag: FieldTag? = null,
    isPassword: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = Vault.Ink, modifier = Modifier.weight(1f))
            when (tag) {
                FieldTag.Required -> Text("Required", style = MaterialTheme.typography.labelSmall, color = Vault.Terracotta)
                FieldTag.Optional -> Text("Optional", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal), color = Vault.InkMuted)
                null -> Unit
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            enabled = enabled,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            placeholder = placeholder?.let { { Text(it, style = MaterialTheme.typography.bodyMedium, color = Vault.InkMuted) } },
            leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null, tint = if (error != null) Vault.ErrorText else Vault.InkSecondary) } },
            trailingIcon = when {
                isPassword -> {
                    {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                tint = Vault.InkSecondary,
                            )
                        }
                    }
                }
                trailing != null -> trailing
                else -> null
            },
            isError = error != null,
            visualTransformation = if (isPassword && !showPassword) PasswordVisualTransformation() else VisualTransformation.None,
            singleLine = singleLine,
            minLines = minLines,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Vault.Teal,
                unfocusedBorderColor = Vault.Border,
                errorBorderColor = Vault.Error,
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                disabledContainerColor = Color.White.copy(alpha = 0.7f),
                errorContainerColor = Vault.ErrorBg,
                cursorColor = Vault.Teal,
            ),
        )
        if (error != null) {
            Row(Modifier.padding(top = 6.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = Vault.ErrorText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(error, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = Vault.ErrorText)
            }
        } else if (helper != null) {
            Text(helper, style = MaterialTheme.typography.bodySmall, color = Vault.Teal, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        }
    }
}

enum class FieldTag { Required, Optional }

// ---------------------------------------------------------------- Notes & banners

enum class NoteTone { Info, Success, Warning, Error }

@Composable
fun InfoNote(text: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Filled.Info, tone: NoteTone = NoteTone.Info, bold: String? = null) {
    val (bg, border, fg) = when (tone) {
        NoteTone.Info -> Triple(Vault.Parchment, Vault.Border, Vault.InkSecondary)
        NoteTone.Success -> Triple(Vault.TealSoft, Vault.TealSoftBorder, Vault.TealDark)
        NoteTone.Warning -> Triple(Vault.AmberBg, Vault.AmberBorder, Vault.AmberText)
        NoteTone.Error -> Triple(Vault.ErrorBg, Vault.Error.copy(alpha = 0.4f), Vault.ErrorText)
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg)
            .border(1.dp, border, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = if (tone == NoteTone.Info) Vault.Teal else fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = if (bold != null) androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, color = Vault.Ink)); append(bold); pop()
                append(" "); append(text)
            } else androidx.compose.ui.text.AnnotatedString(text),
            style = MaterialTheme.typography.bodySmall,
            color = fg,
        )
    }
}

// ---------------------------------------------------------------- Top bar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    closeIcon: Boolean = false,
    backEnabled: Boolean = true,
    actions: @Composable () -> Unit = {},
) {
    Column {
        TopAppBar(
            title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack, enabled = backEnabled, modifier = Modifier.size(48.dp)) {
                        Icon(
                            if (closeIcon) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (closeIcon) "Close" else "Back",
                        )
                    }
                }
            },
            actions = { actions() },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Vault.Cream),
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Vault.BorderLight))
    }
}

// ---------------------------------------------------------------- Avatars & images

private val avatarPalette = listOf(
    Color(0xFFE8F1EC) to Color(0xFF23503E),
    Color(0xFFFCECE8) to Color(0xFF8C5035),
    Color(0xFFF5E9D3) to Color(0xFF7A5414),
    Color(0xFFE0EBF5) to Color(0xFF295F87),
    Color(0xFFF3E6F0) to Color(0xFF7A3F6B),
    Color(0xFFEDE7DC) to Color(0xFF5A5144),
)

fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.let { parts ->
        when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2)
            else -> "${parts.first().first()}${parts.last().first()}"
        }
    }.uppercase()

/** Round avatar: the photo if there is one, otherwise coloured initials. */
@Composable
fun PersonAvatar(name: String, photoUrl: String?, size: Dp, modifier: Modifier = Modifier, ring: Color? = null) {
    val (bg, fg) = avatarPalette[name.hashCode().absoluteValue % avatarPalette.size]
    val base = modifier.size(size).clip(CircleShape).let { m -> if (ring != null) m.border(2.dp, ring, CircleShape) else m }
    val fallback: @Composable () -> Unit = {
        Box(Modifier.size(size).background(bg), contentAlignment = Alignment.Center) {
            Text(
                initials(name),
                color = fg,
                fontFamily = Fraunces,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.36f).sp,
                textAlign = TextAlign.Center,
            )
        }
    }
    Box(base.semantics { contentDescription = name }) {
        if (photoUrl == null) fallback() else SubcomposeAsyncImage(
            model = photoUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size),
            loading = { Box(Modifier.size(size).background(Vault.Parchment)) },
            error = { fallback() },
        )
    }
}

/** Small rounded label like "In memory" or "You". */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, bg: Color = Vault.Parchment, fg: Color = Vault.InkSecondary, border: Color? = Vault.Border) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg,
        border = border?.let { BorderStroke(1.dp, it) },
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = fg, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** Centered message with an optional action, used for empty and error states. */
@Composable
fun MessageState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(Color.White).border(2.dp, Vault.Border, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Vault.Teal, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(20.dp))
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary, textAlign = TextAlign.Center)
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(24.dp))
            PrimaryButton(actionText, onAction, modifier = Modifier.width(280.dp))
        }
    }
}
