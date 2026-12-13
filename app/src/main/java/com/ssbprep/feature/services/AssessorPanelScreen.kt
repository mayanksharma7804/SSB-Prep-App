package com.ssbprep.feature.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ssbprep.core.data.auth.AuthRepository
import com.ssbprep.core.data.services.ServicesRepository
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.AppTextField
import com.ssbprep.core.designsystem.component.InfoBanner
import com.ssbprep.core.designsystem.component.LoadingState
import com.ssbprep.core.designsystem.component.MessageState
import com.ssbprep.core.designsystem.component.SecondaryButton
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.RequestStatus
import com.ssbprep.core.model.ServiceRequest
import com.ssbprep.core.model.StaffRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AssessorPanelViewModel @Inject constructor(private val repo: ServicesRepository, auth: AuthRepository) : ViewModel() {
    private val role = MutableStateFlow<StaffRole?>(null)
    val error = MutableStateFlow<String?>(null)

    /** null while loading; requests that are paid or closed (unpaid holds are hidden). */
    val requests: StateFlow<List<ServiceRequest>?> = role.filterNotNull()
        .flatMapLatest { r -> repo.assignedRequests(r.assessorId.takeUnless { r.isAdmin }, r.isAdmin).catch { emit(emptyList()) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val staffRole: StateFlow<StaffRole?> = role

    init { viewModelScope.launch { role.value = auth.staffRole(forceRefresh = true) } }

    fun close(r: ServiceRequest, status: RequestStatus, note: String) = viewModelScope.launch {
        error.value = runCatching { repo.closeRequest(r, status, note) }.exceptionOrNull()?.let { "Couldn't update. Check your connection and try again." }
    }
}

@Composable
fun AssessorPanelScreen(onBack: () -> Unit, vm: AssessorPanelViewModel = hiltViewModel()) {
    val list by vm.requests.collectAsStateWithLifecycle()
    val role by vm.staffRole.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var showClosed by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf<Pair<ServiceRequest, RequestStatus>?>(null) }

    AppScaffold(title = "Assessor panel", onBack = onBack) { padding ->
        val items = list
        when {
            role != null && role?.isStaff != true -> MessageState("Staff only", "This panel is for assessors.", Modifier.padding(padding))
            items == null -> LoadingState(Modifier.padding(padding))
            else -> {
                val shown = items.filter { (it.status == RequestStatus.Paid) != showClosed }
                LazyColumn(
                    Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                    contentPadding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            FilterChip(!showClosed, { showClosed = false }, label = { Text("Active (${items.count { it.status == RequestStatus.Paid }})") })
                            FilterChip(showClosed, { showClosed = true }, label = { Text("Closed") })
                        }
                    }
                    error?.let { item { InfoBanner(it, tone = TagTone.Warning) } }
                    if (shown.isEmpty()) item {
                        Text(
                            if (showClosed) "Nothing closed yet." else "No active requests. Candidates contact you on Telegram after paying; they'll also show up here.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(shown, key = { it.service.code + it.id }) { r ->
                        Column {
                            RequestRow(r, onClick = {}, showCandidate = true)
                            r.entry?.let { Text("Entry: $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = Spacing.md, top = 4.dp)) }
                            r.staffNote?.let { Text("Note: $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = Spacing.md, top = 4.dp)) }
                            if (r.status == RequestStatus.Paid) {
                                Row(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    SecondaryButton("Mark completed", { closing = r to RequestStatus.Completed }, modifier = Modifier.weight(1f), fullWidth = false)
                                    SecondaryButton("Cancel", { closing = r to RequestStatus.Cancelled }, modifier = Modifier.weight(1f), fullWidth = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    closing?.let { (r, status) ->
        var note by remember(r.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { closing = null },
            title = { Text(if (status == RequestStatus.Completed) "Mark completed?" else "Cancel this request?") },
            text = {
                Column {
                    Text(
                        if (status == RequestStatus.Completed) "${r.name} will see it as completed, with your note."
                        else "${r.name} will see it as cancelled. Arrange any refund or new slot with them on Telegram.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    AppTextField(note, { note = it.take(500) }, label = "Note for the candidate (optional)", singleLine = false, minLines = 2, modifier = Modifier.padding(top = Spacing.sm))
                }
            },
            confirmButton = { TextButton(onClick = { vm.close(r, status, note); closing = null }) { Text("Confirm") } },
            dismissButton = { TextButton(onClick = { closing = null }) { Text("Back") } },
        )
    }
}

