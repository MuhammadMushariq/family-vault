package com.example.familyvault.feature.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.familyvault.BuildConfig
import com.example.familyvault.ui.components.VaultLogo
import com.example.familyvault.ui.components.VaultTopBar
import com.example.familyvault.ui.theme.Vault

/** Plain-language answers to "who can see / change what?" — the rules the app actually follows. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    Scaffold(topBar = { VaultTopBar("Help & about", onBack = onBack) }, containerColor = Vault.Cream) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("How Family Vault works", style = MaterialTheme.typography.headlineSmall)
            HelpCard(Icons.Outlined.Groups, "Everyone is equal",
                "There are no admins or special roles. Everyone in the family can add photos, stories, recipes and documents, and help build the family tree.")
            HelpCard(Icons.Outlined.Edit, "Who can change what",
                "Only the person who added a photo, story, recipe or document can edit or delete it.\n\nThe family tree and people's profiles are shared: anyone can add or correct them, and the app remembers who made each change.")
            HelpCard(Icons.Outlined.Lock, "Who can see what",
                "Each item has its own setting: Only me, Selected people, or Entire family. Photos, stories and recipes start as Entire family. Documents start as Only me.\n\nIf something isn't shared with you, you won't see it anywhere in the app — not in lists, search, activity or downloads.")
            HelpCard(Icons.Outlined.Key, "Invite codes",
                "Anyone in the family can share the invite code. Whoever enters it joins straight away, so only share it with relatives. Codes last 30 days and a new one is made automatically. If a code was shared by mistake, tap “Get a new code” on the Members screen.")
            HelpCard(Icons.Outlined.AccountTree, "“This is me”",
                "Find yourself in the tree and tap “This is me”. Your photo then appears next to the things you add, and relatives can find your profile from the Members list.")
            HelpCard(Icons.AutoMirrored.Outlined.Logout, "Leaving and the person who started the family",
                "Anyone can leave a family; what they added stays for the others. The person who started the family is the only one who can remove members or delete the family. If they leave, the person who has been a member the longest takes over those two jobs.")
            HelpCard(Icons.Outlined.Download, "Keeping your own copy",
                "Family settings › Download a copy saves a .zip to your phone with every photo, story, recipe, document and the family tree that you can see.")

            Spacer(Modifier.size(8.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                VaultLogo(size = 56.dp)
                Spacer(Modifier.size(8.dp))
                Text("Family Vault", style = MaterialTheme.typography.titleMedium)
                Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = Vault.InkMuted)
                Text(
                    "A private place for your family's photos, voices, recipes and records.",
                    style = MaterialTheme.typography.bodySmall, color = Vault.InkSecondary, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, start = 24.dp, end = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun HelpCard(icon: ImageVector, title: String, text: String) {
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White, border = BorderStroke(1.dp, Vault.Border), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Vault.TealSoft), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Vault.Teal) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.size(4.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = Vault.InkSecondary)
            }
        }
    }
}
