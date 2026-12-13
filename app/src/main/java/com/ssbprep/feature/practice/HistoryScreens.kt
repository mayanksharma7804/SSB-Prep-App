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
import androidx.compose.runtime.setValue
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
import com.ssbprep.core.export.ExportSection
import com.ssbprep.core.export.ResponsesExporter
import com.ssbprep.core.export.itemLabel
import com.ssbprep.core.export.sectionTitle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import kotlinx.coroutines.flow.receiveAsFlow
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

data class ReviewItem(val test: TestType, val set: Int, val prompts: List<String>, val responses: List<String>)

sealed interface ExportEvent {
    data class Saved(val fileName: String) : ExportEvent
    data class Share(val intent: android.content.Intent) : ExportEvent
    data class Failed(val message: String) : ExportEvent
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    savedState: SavedStateHandle,
    @param:dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val dao: AttemptDao,
    private val json: Json,
    val content: PracticeContentRepository,
) : ViewModel() {
    private val ids = savedState.toRoute<ReviewRoute>().attemptIds.split(',').mapNotNull { it.toLongOrNull() }
    private val _items = MutableStateFlow<List<ReviewItem>?>(null)
    val items: StateFlow<List<ReviewItem>?> = _items
    private val _events = kotlinx.coroutines.channels.Channel<ExportEvent>(kotlinx.coroutines.channels.Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    init {
        viewModelScope.launch {
            _items.value = ids.mapNotNull { dao.get(it) }.map { a ->
                ReviewItem(
                    TestType.from(a.test),
                    a.setNumber,
                    runCatching { json.decodeFromString<List<String>>(a.promptsJson) }.getOrDefault(emptyList()),
                    runCatching { json.decodeFromString<List<String>>(a.responsesJson) }.getOrDefault(emptyList()),
                )
            }
        }
    }

    private fun fileBase(list: List<ReviewItem>): String {
        val date = java.time.LocalDate.now().toString()
        return if (list.size > 1) "Full_Dossier_Set_${list.first().set}_$date" else "${list.first().test.code}_Test_${list.first().set}_$date"
    }

    /** Builds a PDF or .txt of these responses, then saves it to Downloads or opens the share sheet. */
    fun export(pdf: Boolean, share: Boolean) {
        val list = _items.value?.takeIf { it.isNotEmpty() } ?: return
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val event = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val sections = list.map { r ->
                        ExportSection(r.test, r.set, r.prompts, r.responses, if (r.test == TestType.TAT) r.prompts.map(content::pictureFromId) else emptyList())
                    }
                    val name = fileBase(list) + if (pdf) ".pdf" else ".txt"
                    val mime = if (pdf) "application/pdf" else "text/plain"
                    val bytes = if (pdf) ResponsesExporter.toPdf(context, sections) else ResponsesExporter.toText(sections).toByteArray()
                    when {
                        share -> ExportEvent.Share(ResponsesExporter.shareIntent(context, name, mime, bytes))
                        ResponsesExporter.saveToDownloads(context, name, mime, bytes) != null -> ExportEvent.Saved(name)
                        // Android 9 and older: no direct Downloads access without a permission, so share instead.
                        else -> ExportEvent.Share(ResponsesExporter.shareIntent(context, name, mime, bytes))
                    }
                }
            }.getOrElse { ExportEvent.Failed("Couldn't create the file. Please try again.") }
            _busy.value = false
            _events.send(event)
        }
    }
}

@Composable
fun ReviewScreen(onBack: () -> Unit, vm: ReviewViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val snackbar = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
    var menu by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is ExportEvent.Saved -> snackbar.showSnackbar("Saved to Downloads › SSB Prep › ${e.fileName}")
                is ExportEvent.Share -> runCatching { context.startActivity(e.intent) }
                is ExportEvent.Failed -> snackbar.showSnackbar(e.message)
            }
        }
    }

    AppScaffold(
        title = "Your responses",
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            if (!items.isNullOrEmpty()) {
                Box {
                    androidx.compose.material3.IconButton(onClick = { menu = true }, enabled = !busy) {
                        if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                        else androidx.compose.material3.Icon(Icons.Rounded.Download, contentDescription = "Download responses")
                    }
                    androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        androidx.compose.material3.DropdownMenuItem(text = { Text("Download PDF") }, leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.PictureAsPdf, null) }, onClick = { menu = false; vm.export(pdf = true, share = false) })
                        androidx.compose.material3.DropdownMenuItem(text = { Text("Download text file (.txt)") }, leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Description, null) }, onClick = { menu = false; vm.export(pdf = false, share = false) })
                        androidx.compose.material3.DropdownMenuItem(text = { Text("Share PDF…") }, leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Share, null) }, onClick = { menu = false; vm.export(pdf = true, share = true) })
                    }
                }
            }
        },
    ) { padding ->
        val list = items
        if (list == null) {
            LoadingState()
            return@AppScaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = padding.calculateTopPadding(), bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (list.isNotEmpty()) item {
                com.ssbprep.core.designsystem.component.SecondaryButton(
                    "Download as PDF",
                    onClick = { vm.export(pdf = true, share = false) },
                    loading = busy,
                    leadingIcon = Icons.Rounded.Download,
                    modifier = Modifier.padding(top = Spacing.xs),
                )
            }
            list.forEach { item ->
                item { Text(sectionTitle(item.test, item.set), style = MaterialTheme.typography.titleLarge, color = item.test.accent().color, modifier = Modifier.padding(top = Spacing.md)) }
                items(item.prompts.size) { i ->
                    val prompt = item.prompts[i]
                    val response = item.responses.getOrNull(i).orEmpty()
                    AppCard {
                        Text("${i + 1}. ${itemLabel(item.test, i, prompt)}", style = MaterialTheme.typography.titleSmall)
                        if (item.test == TestType.TAT) {
                            Spacer(Modifier.height(6.dp))
                            ReviewPicture(vm.content.pictureFromId(prompt))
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

