package com.ssbprep.feature.home

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppTextField
import com.ssbprep.core.designsystem.component.Avatar
import com.ssbprep.core.designsystem.component.HeroCard
import com.ssbprep.core.designsystem.component.IconBadge
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.StatTile
import com.ssbprep.core.designsystem.component.Tag
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.Accent
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.TestType
import com.ssbprep.feature.practice.accent
import com.ssbprep.feature.practice.icon
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun HomeScreen(
    onAvatar: () -> Unit,
    onStartTest: (TestType, Int) -> Unit,
    onOpenTest: (TestType) -> Unit,
    onFullDossier: () -> Unit,
    onMockInterview: () -> Unit,
    onDossierReview: () -> Unit,
    vm: HomeViewModel = hiltViewModel(),
) {
    val s by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var editCountdown by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
        contentPadding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = Spacing.xs)) {
                Column(Modifier.weight(1f)) {
                    Text(s.greeting + ",", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(s.firstName.ifBlank { "Cadet" }, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onAvatar, modifier = Modifier.size(52.dp)) { Avatar(s.photo, s.initial, size = 44.dp) }
            }
        }
        item {
            CountdownCard(s, onEdit = { editCountdown = true }, onPinWidget = {
                if (!com.ssbprep.widget.CountdownWidget.requestPin(context)) {
                    android.widget.Toast.makeText(context, "Long-press your home screen → Widgets → SSB Prep to add it.", android.widget.Toast.LENGTH_LONG).show()
                }
            })
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                StatTile("${s.streakDays}", if (s.streakDays == 1) "Day streak" else "Day streak", Modifier.weight(1f), Icons.Rounded.LocalFireDepartment, AppTheme.extended.accents.amber.color)
                StatTile("${s.testsDone}", "Tests done", Modifier.weight(1f), Icons.Rounded.CheckCircle, AppTheme.extended.accents.green.color)
                StatTile("${s.setsOpen}/6", "Sets open", Modifier.weight(1f), Icons.Rounded.LockOpen, AppTheme.extended.accents.violet.color)
            }
        }
        s.upNext?.let { next -> item { UpNextCard(next) { onStartTest(next.test, next.set) } } }
        item { SectionHeader("Quick practice") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                listOf(TestType.TAT to "12 pictures", TestType.WAT to "60 words", TestType.SRT to "60 situations").forEach { (t, sub) ->
                    QuickTile(t.code, sub, t.icon, t.accent(), Modifier.weight(1f)) { onOpenTest(t) }
                }
            }
        }
        item {
            HeroCard(AppTheme.extended.dossierStart, AppTheme.extended.dossierEnd, onClick = onFullDossier, contentPadding = PaddingValues(Spacing.md)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MilitaryTech, null, tint = Color(0xFFFFD166))
                    Spacer(Modifier.width(Spacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text("Attempt a full dossier", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text("TAT · WAT · SRT · SDT back to back", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White)
                }
            }
        }
        item { SectionHeader("Get expert feedback") }
        item { ServiceCard("1-on-1 Mock Interview", "A live interview with a recommended candidate, plus detailed feedback.", "₹599", Icons.Rounded.RecordVoiceOver, AppTheme.extended.accents.green, onMockInterview) }
        item { ServiceCard("Psych Dossier Analysis", "Get your TAT/WAT/SRT/SD answers reviewed by a recommended candidate.", "₹199", Icons.Rounded.Description, AppTheme.extended.accents.pink, onDossierReview) }
        if (s.news.isNotEmpty()) {
            item { SectionHeader("Defence brief") }
            item {
                AppCard(contentPadding = PaddingValues(vertical = Spacing.xs, horizontal = Spacing.md)) {
                    s.news.forEachIndexed { i, n ->
                        NewsRow(n) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, n.link.toUri())) } }
                        if (i != s.news.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(Spacing.lg)) }
    }

    if (editCountdown) CountdownDialog(s, onDismiss = { editCountdown = false }, onSave = { l, d -> vm.saveCountdown(l, d); editCountdown = false }, onClear = { vm.clearCountdown(); editCountdown = false })
}

@Composable
private fun CountdownCard(s: HomeUi, onEdit: () -> Unit, onPinWidget: () -> Unit) {
    val days = s.daysLeft
    if (s.countdown == null || days == null) {
        AppCard(onClick = onEdit) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.CalendarMonth, tint = AppTheme.extended.accents.blue.color, container = AppTheme.extended.accents.blue.container)
                Spacer(Modifier.width(Spacing.sm))
                Column(Modifier.weight(1f)) {
                    Text("Set your SSB date", style = MaterialTheme.typography.titleMedium)
                    Text("Get a countdown here and on your home screen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return
    }
    HeroCard(AppTheme.extended.heroStart, AppTheme.extended.heroEnd, onClick = onEdit) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(s.countdown.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                Spacer(Modifier.height(Spacing.xs))
                when {
                    days > 0 -> Row(verticalAlignment = Alignment.Bottom) {
                        Text("$days", style = MaterialTheme.typography.displayMedium, color = Color.White)
                        Spacer(Modifier.width(Spacing.xs))
                        Text(if (days == 1L) "day to go" else "days to go", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    days == 0L -> Text("It's today. Jai Hind! 🇮🇳", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    else -> Text("Done — set your next date", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                }
                Text(s.dateText, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                Text(
                    "+ Add to home screen",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(top = Spacing.xs).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPinWidget).padding(vertical = 6.dp),
                )
            }
            IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit date", tint = Color.White) }
        }
    }
}

@Composable
private fun UpNextCard(next: UpNext, onStart: () -> Unit) {
    val a = next.test.accent()
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(next.test.icon, tint = a.color, container = a.container)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text("Up next", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${next.test.code} · Set ${next.set}", style = MaterialTheme.typography.titleMedium)
                Text(next.test.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(Spacing.md))
        PrimaryButton("Start ${next.test.code}", onStart, leadingIcon = Icons.AutoMirrored.Rounded.ArrowForward)
    }
}

@Composable
private fun QuickTile(title: String, subtitle: String, icon: ImageVector, accent: Accent, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier = modifier, onClick = onClick, containerColor = accent.container, border = false) {
        IconBadge(icon, tint = accent.color, container = MaterialTheme.colorScheme.surface, size = 36.dp)
        Spacer(Modifier.height(Spacing.sm))
        Text(title, style = MaterialTheme.typography.titleMedium, color = accent.color)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ServiceCard(title: String, subtitle: String, price: String, icon: ImageVector, accent: Accent, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            IconBadge(icon, tint = accent.color, container = accent.container)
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
                    Icon(Icons.Rounded.Verified, null, tint = accent.color, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("2x Recommended · AFSB", style = MaterialTheme.typography.labelMedium, color = accent.color)
                }
            }
        }
    }
}

@Composable
private fun NewsRow(n: NewsHeadline, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Rounded.Newspaper, null, tint = AppTheme.extended.accents.sky.color, modifier = Modifier.size(18.dp).padding(top = 2.dp))
        Spacer(Modifier.width(Spacing.sm))
        Column {
            Text(n.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(n.source, n.time).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountdownDialog(s: HomeUi, onDismiss: () -> Unit, onSave: (String, Long) -> Unit, onClear: () -> Unit) {
    var label by rememberSaveable { mutableStateOf(s.countdown?.label ?: "") }
    val todayUtc = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = s.countdown?.let { LocalDate.ofEpochDay(it.epochDay).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() },
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= todayUtc
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = picker.selectedDateMillis != null, onClick = {
                val day = Instant.ofEpochMilli(picker.selectedDateMillis!!).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                onSave(label, day)
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (s.countdown != null) TextButton(onClick = onClear) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    ) {
        Column {
            AppTextField(label, { label = it.take(40) }, "What's the date for?", placeholder = "e.g. NDA SSB · Allahabad", modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm))
            DatePicker(state = picker, showModeToggle = false, title = null, headline = null)
        }
    }
}
