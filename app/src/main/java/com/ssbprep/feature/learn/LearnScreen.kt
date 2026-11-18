package com.ssbprep.feature.learn

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.ListRow
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.TabScreen
import com.ssbprep.core.designsystem.theme.Accent
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing

data class LearnEntry(val id: String, val title: String, val subtitle: String, val icon: ImageVector, val accent: Accent)

@Composable
fun LearnScreen(onOpen: (String) -> Unit, onSearch: () -> Unit) {
    val a = AppTheme.extended.accents
    val process = listOf(
        LearnEntry("procedure", "The 5-day SSB procedure", "Reporting to conference, day by day", Icons.Rounded.CalendarMonth, a.blue),
        LearnEntry("screening", "Screening", "OIR and PPDT", Icons.Rounded.Visibility, a.sky),
        LearnEntry("psychology", "Psychology tests", "TAT, WAT, SRT, SD", Icons.Rounded.Psychology, a.violet),
        LearnEntry("gto", "GTO tasks", "GD, GPE, PGT, HGT, IO, CT, FGT", Icons.Rounded.Groups, a.teal),
        LearnEntry("interview", "Personal interview", "28-topic guide, CIQs, SWOT", Icons.Rounded.RecordVoiceOver, a.green),
    )
    val knowledge = listOf(
        LearnEntry("olq", "Officer Like Qualities", "15 OLQs + self-assessment", Icons.Rounded.Star, a.amber),
        LearnEntry("forces", "Forces knowledge", "Army, Navy, IAF, missiles, awards", Icons.Rounded.Shield, a.army),
        LearnEntry("lecturette", "Lecturette topics", "Grouped by difficulty", Icons.Rounded.MilitaryTech, a.pink),
    )
    TabScreen(title = "Learn", subtitle = "Everything you need to know, in one place.") {
        item {
            AppCard(onClick = onSearch, contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.size(Spacing.sm))
                    Text("Search topics, ranks, OLQs…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { SectionHeader("The SSB process") }
        item { EntryGroup(process, onOpen) }
        item { SectionHeader("Knowledge") }
        item { EntryGroup(knowledge, onOpen) }
    }
}

@Composable
private fun EntryGroup(entries: List<LearnEntry>, onOpen: (String) -> Unit) {
    AppCard(contentPadding = PaddingValues(Spacing.xs)) {
        entries.forEach { e -> ListRow(e.title, subtitle = e.subtitle, icon = e.icon, accent = e.accent, onClick = { onOpen(e.id) }) }
    }
}
