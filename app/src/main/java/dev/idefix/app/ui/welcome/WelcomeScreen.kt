package dev.idefix.app.ui.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Lucide
import dev.idefix.app.ui.components.Pill
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.poster

@Composable
fun WelcomeScreen(error: String?, onSelectVault: () -> Unit) {
    val palette = LocalPalette.current
    Column(
        Modifier.fillMaxSize().background(palette.background).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        Arrangement.spacedBy(16.dp, Alignment.Bottom),
    ) {
        Text("Idefix", color = palette.primary, style = poster(112.sp))
        Text("Your Obsidian vault, tasks and lectures.", style = poster(40.sp))
        Text(
            "Select the vault folder. Idefix reads and writes only inside it, and nothing leaves this device.",
            Modifier.widthIn(max = 480.dp),
            palette.muted,
        )
        error?.let { Text(it, color = palette.danger) }
        Pill("Select vault folder", onSelectVault, Modifier.padding(vertical = 16.dp), icon = Lucide.FolderOpen)
    }
}
