package dev.idefix.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.idefix.app.BuildConfig
import dev.idefix.app.domain.model.IndexState
import dev.idefix.app.domain.model.ThemeMode
import dev.idefix.app.ui.AppUiState
import dev.idefix.app.ui.AppViewModel
import dev.idefix.app.ui.SyncStatus
import dev.idefix.app.ui.components.ButtonStyle
import dev.idefix.app.ui.components.Page
import dev.idefix.app.ui.components.Pill
import dev.idefix.app.ui.components.SectionTitle
import dev.idefix.app.ui.components.Toggle
import dev.idefix.app.ui.components.count
import dev.idefix.app.ui.components.facts
import dev.idefix.app.ui.components.relativeTime
import dev.idefix.app.ui.components.wide
import dev.idefix.app.ui.theme.LocalPalette
import dev.idefix.app.ui.theme.Small
import dev.idefix.app.ui.theme.Strong

@Composable
fun SettingsScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    onSelectVault: () -> Unit,
    onSelectLectures: () -> Unit,
    onBack: () -> Unit,
) = Page("Settings", onBack = onBack) {
    wide {
        Section("Appearance") {
            Choices {
                ThemeMode.entries.forEach { theme ->
                    Pill(
                        theme.label,
                        { viewModel.updateSettings { it.copy(theme = theme) } },
                        style = if (theme == state.settings.theme) ButtonStyle.PRIMARY else ButtonStyle.OUTLINE,
                    )
                }
            }
        }
    }
    wide {
        Section("Folders") {
            Setting("Vault", state.vault?.displayName ?: "Not selected") {
                Pill("Change", onSelectVault, style = ButtonStyle.OUTLINE)
            }
            Setting(
                "Lectures",
                state.lectures?.displayName ?: if (state.settings.lectureUri == null) "Not selected" else "Unavailable",
            ) {
                if (state.settings.lectureUri != null) Pill("Remove", viewModel::removeLectures, style = ButtonStyle.GHOST)
                Pill("Change", onSelectLectures, style = ButtonStyle.OUTLINE)
            }
        }
    }
    wide {
        Section("Search") {
            Setting("Match case", "Applies to exact and regex search.") {
                Toggle(state.settings.caseSensitiveSearch, "Match case") { on ->
                    viewModel.updateSettings { it.copy(caseSensitiveSearch = on) }
                }
            }
            Setting("Hidden folders", "Index files and folders whose name starts with a dot.") {
                Toggle(state.settings.includeHidden, "Hidden folders", viewModel::setIncludeHidden)
            }
            IndexSetting(state.sync, viewModel)
            Setting("Recent notes", "Forget opened notes and reading positions.") {
                Pill("Clear", viewModel::clearHistory, style = ButtonStyle.OUTLINE)
            }
        }
    }
    wide {
        Text(
            "Idefix ${BuildConfig.VERSION_NAME}",
            Modifier.padding(top = 24.dp),
            LocalPalette.current.muted,
            style = Small,
        )
    }
}

@Composable
private fun IndexSetting(sync: SyncStatus, viewModel: AppViewModel) {
    val running = sync.index as? IndexState.Running
    val total = running?.total
    Setting(
        "Index",
        when (sync.index) {
            is IndexState.Running -> sync.index.run { if (total == null) "Scanning, $processed found" else "$processed of $total" }
            is IndexState.Failed -> sync.index.message
            else -> facts(
                count(sync.summary.fileCount, "note"),
                sync.summary.lastIndexedAt?.let { "updated ${relativeTime(it)}" },
                sync.summary.failedCount.takeIf { it > 0 }?.let { "$it unreadable" },
            )
        },
    ) {
        if (running == null) {
            Pill("Rebuild", viewModel::rebuild, style = ButtonStyle.OUTLINE)
        } else {
            Pill("Cancel", viewModel::cancelIndexing, style = ButtonStyle.OUTLINE)
        }
    }
    if (running != null && total != null && total > 0) {
        LinearProgressIndicator({ running.processed.toFloat() / total }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) = Column(Modifier.widthIn(max = 640.dp)) {
    SectionTitle(title)
    content()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun Setting(title: String, description: String, control: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = Strong)
        Text(description, color = LocalPalette.current.muted, style = Small)
    }
    control()
}
