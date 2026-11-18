package com.ssbprep.feature.practice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Face3
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.IconBadge
import com.ssbprep.core.designsystem.component.InfoBanner
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.Catalog
import com.ssbprep.core.model.Gender
import com.ssbprep.core.model.TestType

@Composable
fun DossierSetupScreen(
    onBack: () -> Unit,
    onStart: (set: Int, gender: Gender) -> Unit,
    onUnlock: (set: Int) -> Unit,
    vm: PracticeViewModel = hiltViewModel(),
) {
    val s by vm.ui.collectAsStateWithLifecycle()
    var gender by rememberSaveable { mutableStateOf<Gender?>(null) }
    var set by rememberSaveable { mutableStateOf<Int?>(null) }

    AppScaffold(title = "Full dossier", onBack = onBack, bottomBar = {
        Box(Modifier.padding(Spacing.gutter)) {
            PrimaryButton(
                text = if (set == null) "Choose a set" else "Start Set $set",
                onClick = { onStart(set!!, gender!!) },
                enabled = gender != null && set != null,
                leadingIcon = Icons.Rounded.PlayArrow,
            )
        }
    }) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item {
                Text(
                    "You'll take TAT, WAT, SRT and SDT one after another, with a briefing before each — exactly like the psychology day at the SSB.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item { DossierTimeCard() }
            item { SectionHeader("1 · You are") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    ChoiceCard("Male", Icons.Rounded.Face, gender == Gender.Male, Modifier.weight(1f)) { gender = Gender.Male }
                    ChoiceCard("Female", Icons.Rounded.Face3, gender == Gender.Female, Modifier.weight(1f)) { gender = Gender.Female }
                }
            }
            if (gender == Gender.Female) {
                item { InfoBanner("Female-specific TAT pictures are coming soon. Until then you'll get the standard set — the test format is identical.", tone = TagTone.Warning) }
            }
            item { SectionHeader("2 · Choose a set") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    (1..Catalog.MAX_SET).chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            row.forEach { n ->
                                val unlocked = s.entitlements.isUnlocked(n)
                                SetChip(n, unlocked, set == n, Modifier.weight(1f)) {
                                    if (unlocked) set = n else onUnlock(n)
                                }
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), modifier = Modifier.padding(top = Spacing.xs)) {
                    listOf(TestType.TAT, TestType.WAT, TestType.SRT, TestType.SDT).forEach { t ->
                        val a = t.accent()
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            IconBadge(t.icon, tint = a.color, container = a.container, size = 36.dp)
                            Text(t.code, style = MaterialTheme.typography.labelMedium, color = a.color)
                        }
                    }
                }
            }
        }
    }
}

/** Total time of a full dossier (test time only; briefings add a few minutes). */
const val DOSSIER_TOTAL_TEXT = "1 h 54 min"

@Composable
fun DossierTimeCard() {
    val amber = AppTheme.extended.accents.amber
    androidx.compose.material3.Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = amber.container),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Timer, null, tint = amber.color)
                Spacer(Modifier.padding(start = Spacing.xs))
                Text("Total time: $DOSSIER_TOTAL_TEXT", style = MaterialTheme.typography.titleMedium, color = amber.color)
            }
            Spacer(Modifier.height(Spacing.xs))
            listOf(
                TestType.TAT to "54 min  (12 pictures × 4 min 30 s)",
                TestType.WAT to "15 min  (60 words × 15 s)",
                TestType.SRT to "30 min  (60 situations)",
                TestType.SDT to "15 min  (5 headings)",
            ).forEach { (t, d) ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text(t.code, style = MaterialTheme.typography.labelLarge, color = t.accent().color, modifier = Modifier.width(48.dp))
                    Text(d, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "Plus a short briefing before each test. Keep about 2 hours free, a notebook, two pens and water ready, and put your phone on Do Not Disturb.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ChoiceCard(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = AppTheme.extended.accents.blue
    Card(
        onClick = onClick,
        modifier = modifier.heightIn(min = 96.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = if (selected) accent.container else MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) accent.color else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(Spacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = if (selected) accent.color else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.xs))
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SetChip(n: Int, unlocked: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = AppTheme.extended.accents.blue
    Card(
        onClick = onClick,
        modifier = modifier.heightIn(min = 72.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = when {
                selected -> accent.color
                unlocked -> MaterialTheme.colorScheme.surface
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
        ),
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Set $n",
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (!unlocked) Icon(Icons.Rounded.Lock, "Locked", Modifier.padding(top = 2.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            else Text(if (n in Catalog.FREE_SETS) "Free" else "Unlocked", style = MaterialTheme.typography.labelSmall, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
