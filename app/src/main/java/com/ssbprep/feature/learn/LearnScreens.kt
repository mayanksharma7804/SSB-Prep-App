package com.ssbprep.feature.learn

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.ssbprep.core.data.content.LearnBlock
import com.ssbprep.core.data.content.LearnChapter
import com.ssbprep.core.data.content.LearnRepository
import com.ssbprep.core.data.content.LearnSection
import com.ssbprep.core.data.content.LearnTopic
import com.ssbprep.core.data.content.SearchHit
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.AppTextField
import com.ssbprep.core.designsystem.component.ListRow
import com.ssbprep.core.designsystem.component.LoadingState
import com.ssbprep.core.designsystem.component.MessageState
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.theme.Accent
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.TestType
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class LearnViewModel @Inject constructor(val repo: LearnRepository) : ViewModel()

/** Colour per Learn section, matching the Learn tab. */
@Composable
fun sectionAccent(id: String): Accent {
    val a = AppTheme.extended.accents
    return when (id) {
        "procedure" -> a.blue
        "screening" -> a.sky
        "psychology" -> a.violet
        "gto" -> a.teal
        "interview" -> a.green
        "olq" -> a.amber
        "forces" -> a.army
        "lecturette" -> a.pink
        else -> a.blue
    }
}

// ---------------------------------------------------------------------------------------------

@Composable
fun SectionScreen(
    sectionId: String,
    onBack: () -> Unit,
    onTopic: (String) -> Unit,
    onPractice: (TestType) -> Unit,
    vm: LearnViewModel = hiltViewModel(),
    onOlqAssessment: (() -> Unit)? = null,
) {
    val section by produceState<LearnSection?>(null, sectionId) { value = vm.repo.section(sectionId) }
    val accent = sectionAccent(sectionId)
    val loaded = section
    // A section with a single topic shows that topic directly (no extra tap, no back-stack loop).
    if (loaded != null && loaded.topics.size == 1) {
        TopicScreen(sectionId, loaded.topics.first().id, onBack, onPractice, vm, onOlqAssessment)
        return
    }
    AppScaffold(title = loaded?.title ?: "", onBack = onBack) { padding ->
        val s = loaded
        if (s == null) {
            LoadingState()
            return@AppScaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = padding.calculateTopPadding(), bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            s.subtitle?.let { item { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            item {
                AppCard(contentPadding = PaddingValues(Spacing.xs)) {
                    s.topics.forEachIndexed { i, t ->
                        ListRow(
                            t.title,
                            subtitle = t.summary,
                            onClick = { onTopic(t.id) },
                            trailing = null,
                            icon = null,
                        )
                        if (i != s.topics.lastIndex) HorizontalDivider(Modifier.padding(horizontal = Spacing.xs), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(accent.color))
                    Spacer(Modifier.width(Spacing.xs))
                    Text("${s.topics.size} topics", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------

@Composable
fun TopicScreen(
    sectionId: String,
    topicId: String,
    onBack: () -> Unit,
    onPractice: (TestType) -> Unit,
    vm: LearnViewModel = hiltViewModel(),
    onOlqAssessment: (() -> Unit)? = null,
) {
    val topic by produceState<LearnTopic?>(null, sectionId, topicId) { value = vm.repo.topic(sectionId, topicId) }
    val accent = sectionAccent(sectionId)
    AppScaffold(title = topic?.title ?: "", onBack = onBack) { padding ->
        val t = topic
        if (t == null) {
            LoadingState()
            return@AppScaffold
        }
        val single = t.chapters.size == 1
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = padding.calculateTopPadding(), bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            t.summary?.let { item { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            items(t.chapters.size) { i -> ChapterCard(t.chapters[i], accent, startExpanded = single || i == 0) }
            if (t.id == "olqs" && onOlqAssessment != null) {
                item {
                    Spacer(Modifier.height(Spacing.xs))
                    PrimaryButton("Rate yourself on the 15 OLQs", onOlqAssessment, leadingIcon = Icons.AutoMirrored.Rounded.ArrowForward)
                }
            }
            t.practice?.let { code ->
                item {
                    Spacer(Modifier.height(Spacing.xs))
                    PrimaryButton("Practise ${code} now", { onPractice(TestType.from(code)) }, leadingIcon = Icons.AutoMirrored.Rounded.ArrowForward)
                }
            }
        }
    }
}

@Composable
private fun ChapterCard(c: LearnChapter, accent: Accent, startExpanded: Boolean) {
    var expanded by rememberSaveable(c.title) { mutableStateOf(startExpanded || c.title == null) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chev")
    AppCard(contentPadding = PaddingValues(0.dp)) {
        if (c.title != null) {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(width = 4.dp, height = 28.dp).clip(CircleShape).background(accent.color))
                Spacer(Modifier.width(Spacing.sm))
                Column(Modifier.weight(1f)) {
                    Text(c.title, style = MaterialTheme.typography.titleMedium)
                    c.summary?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Icon(Icons.Rounded.ExpandMore, if (expanded) "Collapse" else "Expand", Modifier.rotate(rotation), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        AnimatedVisibility(expanded) {
            Column(
                Modifier.padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.md, top = if (c.title == null) Spacing.md else 0.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                c.blocks.forEach { BlockView(it, accent) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockView(b: LearnBlock, accent: Accent) {
    val context = LocalContext.current
    when (b.type) {
        "text" -> Text(b.text.orEmpty(), style = MaterialTheme.typography.bodyMedium)
        "bullets" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            b.title?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
            b.bullets.forEach { Bullet(it, accent) }
        }
        "tips" -> Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(accent.container).padding(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lightbulb, null, tint = accent.color, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(b.title ?: "Tips", style = MaterialTheme.typography.titleSmall, color = accent.color)
            }
            b.bullets.forEach { Bullet(it, accent) }
        }
        "items" -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            b.items.forEach { item ->
                Column {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = accent.color)
                    Spacer(Modifier.height(2.dp))
                    Text(item.body, style = MaterialTheme.typography.bodyMedium)
                    item.mapUrl?.takeIf { it.startsWith("https://") }?.let { url ->
                        Row(
                            Modifier.padding(top = 4.dp).clip(MaterialTheme.shapes.extraSmall).clickable {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Place, null, tint = AppTheme.extended.accents.sky.color, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("View on map", style = MaterialTheme.typography.labelLarge, color = AppTheme.extended.accents.sky.color)
                        }
                    }
                }
            }
        }
        "ranks" -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            b.groups.forEach { g ->
                Text(g.name, style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    g.ranks.forEachIndexed { i, r ->
                        Text(
                            "${i + 1}. $r",
                            style = MaterialTheme.typography.labelLarge,
                            color = accent.color,
                            modifier = Modifier.clip(CircleShape).background(accent.container).padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
        else -> Unit
    }
}

@Composable
private fun Bullet(text: String, accent: Accent) {
    Row {
        Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(accent.color))
        Spacer(Modifier.width(Spacing.sm))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------------------------------------------------------------------------------------------

@Composable
fun LearnSearchScreen(onBack: () -> Unit, onOpen: (sectionId: String, topicId: String) -> Unit, vm: LearnViewModel = hiltViewModel()) {
    var query by rememberSaveable { mutableStateOf("") }
    val hits by produceState<List<SearchHit>>(emptyList(), query) { value = vm.repo.search(query) }
    val focus = androidx.compose.runtime.remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AppScaffold(title = "Search", onBack = onBack) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding()).padding(horizontal = Spacing.gutter)) {
            AppTextField(query, { query = it }, "Search topics, ranks, OLQs…", leadingIcon = Icons.Rounded.Search, imeAction = ImeAction.Search, modifier = Modifier.focusRequester(focus))
            Spacer(Modifier.height(Spacing.sm))
            when {
                query.trim().length < 2 -> MessageState("Search everything", "Try \"Agni\", \"Param Vir Chakra\", \"Command task\" or \"Initiative\".", icon = Icons.Rounded.Search)
                hits.isEmpty() -> MessageState("No results", "Try a different word.", icon = Icons.Rounded.Search)
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.xs), contentPadding = PaddingValues(bottom = Spacing.xl)) {
                    items(hits, key = { it.section.id + it.topic.id }) { h ->
                        val a = sectionAccent(h.section.id)
                        AppCard(onClick = { onOpen(h.section.id, h.topic.id) }) {
                            Text(h.section.title.uppercase(), style = MaterialTheme.typography.labelSmall, color = a.color)
                            Text(h.topic.title, style = MaterialTheme.typography.titleSmall)
                            Text(h.snippet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}
