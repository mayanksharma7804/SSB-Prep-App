package com.ssbprep.feature.practice

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil3.compose.AsyncImage
import com.ssbprep.core.data.content.PracticeContentRepository
import com.ssbprep.core.data.content.TatPicture
import com.ssbprep.core.data.db.AttemptDao
import com.ssbprep.core.data.db.AttemptEntity
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.Chevron
import com.ssbprep.core.designsystem.component.IconBadge
import com.ssbprep.core.designsystem.component.LoadingState
import com.ssbprep.core.designsystem.component.MessageState
import com.ssbprep.core.designsystem.component.Tag
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.TestType
import com.ssbprep.core.navigation.ReviewRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

/** A history row: either one test, or a full-dossier run (several attempts). */
data class HistoryEntry(val attempts: List<AttemptEntity>) {
    val isDossier get() = attempts.first().dossierRunId != null
    val startedAt get() = attempts.minOf { it.startedAt }
    val complete get() = attempts.all { it.finishedAt != null } && (!isDossier || attempts.size == 4)
}

@HiltViewModel
class HistoryViewModel @Inject constructor(dao: AttemptDao) : ViewModel() {
    val entries: StateFlow<List<HistoryEntry>?> = dao.observeAll().map { all ->
        val (dossier, single) = all.partition { it.dossierRunId != null }
        (dossier.groupBy { it.dossierRunId }.values.map { HistoryEntry(it.sortedBy { a -> a.startedAt }) } + single.map { HistoryEntry(listOf(it)) })
            .sortedByDescending { it.startedAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun HistoryScreen(onBack: () -> Unit, onOpen: (List<Long>) -> Unit, vm: HistoryViewModel = hiltViewModel()) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    AppScaffold(title = "Practice history", onBack = onBack) { padding ->
        val list = entries
        when {
            list == null -> LoadingState()
            list.isEmpty() -> MessageState("No attempts yet", "Finish a test and it will show up here.", icon = Icons.Rounded.History)
            else -> LazyColumn(
                contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = padding.calculateTopPadding(), bottom = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(list, key = { it.attempts.first().id }) { e ->
                    val first = e.attempts.first()
                    val t = TestType.from(first.test)
                    AppCard(onClick = { onOpen(e.attempts.map { it.id }) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (e.isDossier) IconBadge(Icons.Rounded.MilitaryTech, tint = AppTheme.extended.accents.navy.color, container = AppTheme.extended.accents.navy.container)
                            else IconBadge(t.icon, tint = t.accent().color, container = t.accent().container)
                            Spacer(Modifier.width(Spacing.sm))
                            Column(Modifier.weight(1f)) {
                                Text(if (e.isDossier) "Full dossier · Set ${first.setNumber}" else "${t.code} · Set ${first.setNumber}", style = MaterialTheme.typography.titleSmall)
                                Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(e.startedAt)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Tag(if (e.complete) "Completed" else "Incomplete", tone = if (e.complete) TagTone.Success else TagTone.Warning)
                            Chevron()
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------

data class ReviewItem(val test: TestType, val prompts: List<String>, val responses: List<String>)

@HiltViewModel
class ReviewViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val dao: AttemptDao,
    private val json: Json,
    val content: PracticeContentRepository,
) : ViewModel() {
    private val ids = savedState.toRoute<ReviewRoute>().attemptIds.split(',').mapNotNull { it.toLongOrNull() }
    private val _items = MutableStateFlow<List<ReviewItem>?>(null)
    val items: StateFlow<List<ReviewItem>?> = _items

    init {
        viewModelScope.launch {
            _items.value = ids.mapNotNull { dao.get(it) }.map { a ->
                ReviewItem(
                    TestType.from(a.test),
                    runCatching { json.decodeFromString<List<String>>(a.promptsJson) }.getOrDefault(emptyList()),
                    runCatching { json.decodeFromString<List<String>>(a.responsesJson) }.getOrDefault(emptyList()),
                )
            }
        }
    }
}

@Composable
fun ReviewScreen(onBack: () -> Unit, vm: ReviewViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    AppScaffold(title = "Your responses", onBack = onBack) { padding ->
        val list = items
        if (list == null) {
            LoadingState()
            return@AppScaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = padding.calculateTopPadding(), bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            list.forEach { item ->
                item { Text(item.test.title, style = MaterialTheme.typography.titleLarge, color = item.test.accent().color, modifier = Modifier.padding(top = Spacing.md)) }
                items(item.prompts.size) { i ->
                    val a = item.test.accent()
                    val prompt = item.prompts[i]
                    val response = item.responses.getOrNull(i).orEmpty()
                    AppCard {
                        Text("${item.test.code} ${i + 1}", style = MaterialTheme.typography.labelMedium, color = a.color)
                        Spacer(Modifier.height(6.dp))
                        if (item.test == TestType.TAT) {
                            ReviewPicture(vm.content.pictureFromId(prompt))
                        } else {
                            Text(prompt, style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            response.ifBlank { "— no response typed —" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (response.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewPicture(p: TatPicture) {
    Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(MaterialTheme.shapes.small).background(Color(0xFF111111)), contentAlignment = Alignment.Center) {
        when (p) {
            is TatPicture.Resource -> Image(painterResource(p.resId), null, contentScale = ContentScale.Fit)
            is TatPicture.LocalFile -> AsyncImage(File(p.path), null, contentScale = ContentScale.Fit)
            TatPicture.Blank -> Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(Color.White), contentAlignment = Alignment.Center) {
                Text("Blank slide", color = Color(0xFF6B7280))
            }
        }
    }
}

