package com.example.familyvault.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.familyvault.R

@Composable
fun VaultLogo(size: Dp = 80.dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.vault_logo), contentDescription = "Family Vault logo", modifier = modifier.size(size))
}
