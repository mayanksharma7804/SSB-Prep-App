package com.ssbprep.feature.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.Chevron
import com.ssbprep.core.designsystem.component.IconBadge
import com.ssbprep.core.designsystem.component.Tag
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.Catalog
import com.ssbprep.core.model.TestType

@Composable
fun SetListScreen(
    test: TestType,
    onBack: () -> Unit,
    onStart: (set: Int) -> Unit,
    onUnlock: (set: Int) -> Unit,
    vm: PracticeViewModel = hiltViewModel(),
) {
    val s by vm.ui.collectAsStateWithLifecycle()
    val states = s.tests.firstOrNull { it.test == test }?.sets ?: List(Catalog.MAX_SET) { if (it < 2) SetState.Open else SetState.Locked }
    val accent = test.accent()
    AppScaffold(title = "${test.code} practice sets", onBack = onBack) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = padding.calculateTopPadding(), bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item {
                Text("${test.title} · ${test.format}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(states.size) { i ->
                val set = i + 1
                val st = states[i]
                AppCard(onClick = { if (st == SetState.Locked) onUnlock(set) else onStart(set) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (st) {
                            SetState.Done -> IconBadge(Icons.Rounded.CheckCircle, tint = AppTheme.extended.success, container = AppTheme.extended.successContainer)
                            SetState.Open -> IconBadge(Icons.Rounded.PlayCircle, tint = accent.color, container = accent.container)
                            SetState.Locked -> IconBadge(Icons.Rounded.Lock, tint = MaterialTheme.colorScheme.onSurfaceVariant, container = MaterialTheme.colorScheme.surfaceVariant)
                        }
                        Spacer(Modifier.width(Spacing.sm))
                        Text("Set $set", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        when {
                            set in Catalog.FREE_SETS -> Tag("Free", tone = TagTone.Accent)
                            st == SetState.Locked -> Tag(if (set == s.nextLockedSet) s.nextSetPrice else "Locked", tone = TagTone.Warning)
                            st == SetState.Done -> Tag("Completed", tone = TagTone.Success)
                            else -> Tag("Unlocked", tone = TagTone.Success)
                        }
                        Spacer(Modifier.width(Spacing.xs))
                        Chevron()
                    }
                }
            }
        }
    }
}
