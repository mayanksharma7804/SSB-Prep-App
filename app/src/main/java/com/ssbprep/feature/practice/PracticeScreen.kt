package com.ssbprep.feature.practice

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.Chevron
import com.ssbprep.core.designsystem.component.IconBadge
import com.ssbprep.core.designsystem.component.ListRow
import com.ssbprep.core.designsystem.component.SecondaryButton
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.TabScreen
import com.ssbprep.core.designsystem.component.Tag
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.Spacing

enum class SetState { Done, Open, Locked }

data class TestCardUi(
    val code: String,
    val name: String,
    val format: String,
    val icon: ImageVector,
    val sets: List<SetState>,
)

private val sampleTests = listOf(
    TestCardUi("TAT", "Thematic Apperception Test", "12 pictures · 30 s view · 4 min write", Icons.Rounded.Image,
        listOf(SetState.Done, SetState.Open, SetState.Locked, SetState.Locked, SetState.Locked, SetState.Locked)),
    TestCardUi("WAT", "Word Association Test", "60 words · 15 s each", Icons.Rounded.TextFields,
        listOf(SetState.Done, SetState.Done, SetState.Locked, SetState.Locked, SetState.Locked, SetState.Locked)),
    TestCardUi("SRT", "Situation Reaction Test", "60 situations · 30 min", Icons.Rounded.Bolt,
        listOf(SetState.Open, SetState.Open, SetState.Locked, SetState.Locked, SetState.Locked, SetState.Locked)),
)

@Composable
fun PracticeScreen(
    tests: List<TestCardUi> = sampleTests,
    onOpenTest: (String) -> Unit = {},
    onUnlock: () -> Unit = {},
    onSdt: () -> Unit = {},
    onHistory: () -> Unit = {},
) {
    TabScreen(title = "Practice", subtitle = "Real SSB timing. Sets 1–2 of every test are free.") {
        items(tests.size) { i -> TestCard(tests[i]) { onOpenTest(tests[i].code) } }
        item {
            AppCard(containerColor = MaterialTheme.colorScheme.primaryContainer, border = false) {
                Text("Unlock Set 3", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(
                    "One purchase opens Set 3 of TAT, WAT and SRT together.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(Spacing.sm))
                SecondaryButton("Unlock for ₹50", onUnlock, leadingIcon = Icons.Rounded.Lock)
            }
        }
        item { SectionHeader("More") }
        item {
            AppCard(contentPadding = PaddingValues(Spacing.xs)) {
                ListRow("Self Description (SDT)", subtitle = "Draft your 5 paragraphs and refine them over time", icon = Icons.Rounded.EditNote, onClick = onSdt)
                ListRow("Practice history", subtitle = "Review your past responses", icon = Icons.Rounded.History, onClick = onHistory)
            }
        }
    }
}

@Composable
private fun TestCard(test: TestCardUi, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(test.icon)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(test.code, style = MaterialTheme.typography.titleMedium)
                Text(test.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Chevron()
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(test.format, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            test.sets.forEachIndexed { i, s ->
                when (s) {
                    SetState.Done -> Tag("Set ${i + 1}", tone = TagTone.Success, icon = Icons.Rounded.Check)
                    SetState.Open -> Tag("Set ${i + 1}", tone = TagTone.Accent)
                    SetState.Locked -> Tag("Set ${i + 1}", tone = TagTone.Neutral, icon = Icons.Rounded.Lock)
                }
            }
        }
    }
}
