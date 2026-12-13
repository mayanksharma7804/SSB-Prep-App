package com.ssbprep.feature.practice

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.Chevron
import com.ssbprep.core.designsystem.component.HeroCard
import com.ssbprep.core.designsystem.component.IconBadge
import com.ssbprep.core.designsystem.component.ListRow
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.TabScreen
import com.ssbprep.core.designsystem.component.Tag
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.TestType

@Composable
fun PracticeScreen(
    onOpenTest: (TestType) -> Unit,
    onFullDossier: () -> Unit,
    onUnlock: (Int) -> Unit,
    onHistory: () -> Unit,
    vm: PracticeViewModel = hiltViewModel(),
) {
    val s by vm.ui.collectAsStateWithLifecycle()
    TabScreen(title = "Practice", subtitle = "Real SSB timing. Sets 1–2 of every test are free.") {
        item { FullDossierCard(s.dossiersDone, onFullDossier) }
        item { SectionHeader("Individual tests") }
        items(s.tests.size) { i -> TestCard(s.tests[i], onUnlock = onUnlock) { onOpenTest(s.tests[i].test) } }
        item {
            val sdt = TestType.SDT.accent()
            AppCard(onClick = { onOpenTest(TestType.SDT) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(TestType.SDT.icon, tint = sdt.color, container = sdt.container)
                    Spacer(Modifier.width(Spacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text("SDT", style = MaterialTheme.typography.titleMedium)
                        Text("Self Description Test · ${TestType.SDT.format}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Chevron()
                }
            }
        }
        item {
            val next = s.nextLockedSet
            if (next != null) UnlockCard(next, s.nextSetPrice) { onUnlock(next) } else AllUnlockedCard()
        }
        item { SectionHeader("More") }
        item {
            AppCard(contentPadding = PaddingValues(Spacing.xs)) {
                ListRow(
                    "Practice history",
                    subtitle = if (s.attemptsDone == 0) "Your completed tests will appear here" else "${s.attemptsDone} completed · review your responses",
                    icon = Icons.Rounded.History,
                    accent = AppTheme.extended.accents.blue,
                    onClick = onHistory,
                )
            }
        }
    }
}

@Composable
private fun FullDossierCard(done: Int, onClick: () -> Unit) {
    HeroCard(AppTheme.extended.dossierStart, AppTheme.extended.dossierEnd, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.MilitaryTech, null, tint = Color(0xFFFFD166), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("PSYCH DAY SIMULATION", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
        }
        Spacer(Modifier.height(Spacing.xs))
        Text("Attempt full dossier", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Text(
            "TAT → WAT → SRT → SDT, back to back with real timings and briefings.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.85f),
        )
        Spacer(Modifier.height(Spacing.md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (done == 0) "Total ${DOSSIER_TOTAL_TEXT}" else "$done completed · ${DOSSIER_TOTAL_TEXT}",style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.weight(1f))
            Text("Start", style = MaterialTheme.typography.labelLarge, color = Color.White)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun TestCard(card: TestCardUi, onUnlock: (Int) -> Unit, onClick: () -> Unit) {
    val accent = card.test.accent()
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(card.test.icon, tint = accent.color, container = accent.container)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(card.test.code, style = MaterialTheme.typography.titleMedium)
                Text(card.test.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Chevron()
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(card.test.format, style = MaterialTheme.typography.labelMedium, color = accent.color)
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            card.sets.forEachIndexed { i, st ->
                when (st) {
                    SetState.Done -> Tag("Set ${i + 1}", tone = TagTone.Success, icon = Icons.Rounded.Check)
                    SetState.Open -> Tag("Set ${i + 1}", tone = TagTone.Accent)
                    // A locked set opens its unlock (payment) screen directly.
                    SetState.Locked -> Tag(
                        "Set ${i + 1}",
                        modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable(onClickLabel = "Unlock set ${i + 1}") { onUnlock(i + 1) },
                        icon = Icons.Rounded.Lock,
                    )
                }
            }
        }
    }
}

@Composable
private fun UnlockCard(set: Int, price: String, onClick: () -> Unit) {
    val amber = AppTheme.extended.accents.amber
    AppCard(onClick = onClick, containerColor = amber.container, border = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Lock, tint = amber.color, container = MaterialTheme.colorScheme.surface)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text("Unlock Set $set", style = MaterialTheme.typography.titleMedium)
                Text("One purchase opens Set $set of TAT, WAT and SRT together.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Tag(price, tone = TagTone.Warning)
        }
    }
}

@Composable
private fun AllUnlockedCard() {
    val green = AppTheme.extended.accents.green
    AppCard(containerColor = green.container, border = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.AutoAwesome, tint = green.color, container = MaterialTheme.colorScheme.surface)
            Spacer(Modifier.width(Spacing.sm))
            Text("All sets unlocked. More sets are on the way!", style = MaterialTheme.typography.titleSmall)
        }
    }
}
