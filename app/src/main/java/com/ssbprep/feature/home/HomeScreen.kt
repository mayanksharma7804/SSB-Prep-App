package com.ssbprep.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.IconBadge
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.StatTile
import com.ssbprep.core.designsystem.component.Tag
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing

data class HomeUiState(
    val greeting: String = "Good evening",
    val firstName: String = "Cadet",
    val countdown: Countdown? = null,
    val resume: ResumeItem? = null,
    val streakDays: Int = 0,
    val testsDone: Int = 0,
    val setsUnlocked: Int = 2,
    val setsTotal: Int = 6,
    val news: List<NewsHeadline> = emptyList(),
) {
    data class Countdown(val label: String, val daysLeft: Int, val dateText: String)
    data class ResumeItem(val title: String, val subtitle: String, val progress: Float)
    data class NewsHeadline(val title: String, val source: String, val time: String)

    companion object {
        val Sample = HomeUiState(
            greeting = "Good evening",
            firstName = "Mayank",
            countdown = Countdown("NDA SSB · Allahabad", 23, "Reporting 11 Dec 2026"),
            resume = ResumeItem("TAT · Set 2", "Picture 5 of 12 · Timed mode", 5 / 12f),
            streakDays = 4,
            testsDone = 12,
            setsUnlocked = 2,
            setsTotal = 6,
            news = listOf(
                NewsHeadline("Indian Navy commissions third indigenous stealth frigate", "PIB", "2h ago"),
                NewsHeadline("IAF begins trials of upgraded Tejas Mk1A avionics", "The Hindu", "5h ago"),
                NewsHeadline("Army expands Agniveer technical intake for 2027", "Indian Express", "Yesterday"),
            ),
        )
    }
}

@Composable
fun HomeScreen(
    state: HomeUiState = HomeUiState.Sample,
    onEditCountdown: () -> Unit = {},
    onResume: () -> Unit = {},
    onPractice: (String) -> Unit = {},
    onMockInterview: () -> Unit = {},
    onDossier: () -> Unit = {},
    onAllNews: () -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
        contentPadding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        item { Greeting(state) }
        item { CountdownCard(state.countdown, onEditCountdown) }
        state.resume?.let { r -> item { ResumeCard(r, onResume) } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                StatTile("${state.streakDays}", "Day streak", Modifier.weight(1f), Icons.Rounded.LocalFireDepartment)
                StatTile("${state.testsDone}", "Tests done", Modifier.weight(1f), Icons.Rounded.CheckCircle)
                StatTile("${state.setsUnlocked}/${state.setsTotal}", "Sets open", Modifier.weight(1f), Icons.Rounded.LockOpen)
            }
        }
        item { SectionHeader("Quick practice") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                QuickTile("TAT", "12 pictures", Icons.Rounded.Image, Modifier.weight(1f)) { onPractice("TAT") }
                QuickTile("WAT", "60 words", Icons.Rounded.TextFields, Modifier.weight(1f)) { onPractice("WAT") }
                QuickTile("SRT", "60 situations", Icons.Rounded.Bolt, Modifier.weight(1f)) { onPractice("SRT") }
            }
        }
        item { SectionHeader("Get expert feedback") }
        item {
            ServiceCard(
                title = "1-on-1 Mock Interview",
                subtitle = "Live interview with a recommended candidate, with detailed feedback.",
                price = "₹599",
                icon = Icons.Rounded.RecordVoiceOver,
                onClick = onMockInterview,
            )
        }
        item {
            ServiceCard(
                title = "Psych Dossier Analysis",
                subtitle = "Upload your TAT/WAT/SRT/SD dossier and get an assessor's review.",
                price = "₹199",
                icon = Icons.Rounded.Description,
                onClick = onDossier,
            )
        }
        if (state.news.isNotEmpty()) {
            item { SectionHeader("Defence brief", actionLabel = "See all", onAction = onAllNews) }
            item {
                AppCard(contentPadding = PaddingValues(vertical = Spacing.xs, horizontal = Spacing.md)) {
                    state.news.forEachIndexed { i, n ->
                        NewsRow(n)
                        if (i != state.news.lastIndex) {
                            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(Spacing.lg)) }
    }
}

@Composable
private fun Greeting(state: HomeUiState) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = Spacing.xs)) {
        Column(Modifier.weight(1f)) {
            Text(state.greeting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(state.firstName, style = MaterialTheme.typography.headlineMedium)
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(state.firstName.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun CountdownCard(countdown: HomeUiState.Countdown?, onEdit: () -> Unit) {
    if (countdown == null) {
        AppCard(onClick = onEdit) {
            Text("Set your SSB date", style = MaterialTheme.typography.titleMedium)
            Text(
                "Add your reporting or exam date to get a countdown on Home and on your home-screen widget.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val onAccent = MaterialTheme.colorScheme.onPrimary
    AppCard(containerColor = MaterialTheme.colorScheme.primary, border = false, onClick = onEdit, contentPadding = PaddingValues(Spacing.lg)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(countdown.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = onAccent.copy(alpha = 0.8f))
                Spacer(Modifier.height(Spacing.xs))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${countdown.daysLeft}", style = MaterialTheme.typography.displayMedium, color = onAccent)
                    Spacer(Modifier.width(Spacing.xs))
                    Text(if (countdown.daysLeft == 1) "day to go" else "days to go", style = MaterialTheme.typography.titleMedium, color = onAccent, modifier = Modifier.padding(bottom = 6.dp))
                }
                Text(countdown.dateText, style = MaterialTheme.typography.bodySmall, color = onAccent.copy(alpha = 0.8f))
            }
            IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit date", tint = onAccent) }
        }
    }
}

@Composable
private fun ResumeCard(item: HomeUiState.ResumeItem, onResume: () -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Image)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text("Continue practice", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        LinearProgressIndicator(
            progress = { item.progress },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(Spacing.md))
        PrimaryButton("Resume", onResume, leadingIcon = Icons.Rounded.PlayArrow)
    }
}

@Composable
private fun QuickTile(title: String, subtitle: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier = modifier, onClick = onClick) {
        IconBadge(icon, size = 36.dp)
        Spacer(Modifier.height(Spacing.sm))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ServiceCard(title: String, subtitle: String, price: String, icon: ImageVector, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            IconBadge(icon, tint = AppTheme.extended.success, container = AppTheme.extended.successContainer)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Tag(price, tone = TagTone.Accent)
                }
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("2x Recommended · AFSB", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun NewsRow(n: HomeUiState.NewsHeadline) {
    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), verticalAlignment = Alignment.Top) {
        Icon(Icons.Rounded.Newspaper, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp).padding(top = 2.dp))
        Spacer(Modifier.width(Spacing.sm))
        Column {
            Text(n.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${n.source} · ${n.time}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
