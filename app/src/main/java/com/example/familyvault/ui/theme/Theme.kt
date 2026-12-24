package com.example.familyvault.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VaultColors = lightColorScheme(
    primary = Vault.Teal,
    onPrimary = Color.White,
    primaryContainer = Vault.TealSoft,
    onPrimaryContainer = Vault.TealDark,
    secondary = Vault.Terracotta,
    onSecondary = Color.White,
    secondaryContainer = Vault.TerracottaSoft,
    onSecondaryContainer = Vault.Ink,
    background = Vault.Cream,
    onBackground = Vault.Ink,
    surface = Vault.Cream,
    onSurface = Vault.Ink,
    surfaceVariant = Vault.Parchment,
    onSurfaceVariant = Vault.InkSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Vault.Cream,
    surfaceContainer = Vault.Parchment,
    surfaceContainerHigh = Vault.Parchment,
    surfaceContainerHighest = Vault.Container,
    outline = Vault.Border,
    outlineVariant = Vault.BorderLight,
    error = Vault.Error,
    onError = Color.White,
    errorContainer = Vault.ErrorBg,
    onErrorContainer = Vault.ErrorText,
)

private val VaultShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

// The approved designs are light-only; a dark palette can be added later.
@Composable
fun FamilyVaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = VaultColors, typography = VaultTypography, shapes = VaultShapes, content = content)
}
