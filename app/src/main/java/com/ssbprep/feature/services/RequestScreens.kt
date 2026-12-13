package com.ssbprep.feature.services

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ssbprep.core.data.services.ServicesRepository
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.HeroCard
import com.ssbprep.core.designsystem.component.InfoBanner
import com.ssbprep.core.designsystem.component.ListRow
import com.ssbprep.core.designsystem.component.LoadingState
import com.ssbprep.core.designsystem.component.MessageState
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.SecondaryButton
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.Tag
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.RequestStatus
import com.ssbprep.core.model.Service
import com.ssbprep.core.model.ServiceRequest
import com.ssbprep.core.model.Slots
import com.ssbprep.core.navigation.ServiceRequestRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/** Loading → Found(request) / Missing. */
sealed interface Loaded<out T> {
    data object Loading : Loaded<Nothing>
    data class Found<T>(val value: T) : Loaded<T>
    data object Missing : Loaded<Nothing>
}

@HiltViewModel
class ServiceRequestViewModel @Inject constructor(savedState: SavedStateHandle, repo: ServicesRepository) : ViewModel() {
    private val route = savedState.toRoute<ServiceRequestRoute>()
    val request: StateFlow<Loaded<ServiceRequest>> = repo.request(Service.from(route.service), route.id)
        .map { if (it == null) Loaded.Missing else Loaded.Found(it) }
        .catch { emit(Loaded.Missing) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Loaded.Loading)
}

private val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

fun ServiceRequest.whenLabel(): String? {
    val d = date ?: return null
    val s = slot ?: return null
    return runCatching { "${LocalDate.parse(d).format(dateFmt)} · ${Slots.label(s)} IST" }.getOrNull()
}

fun RequestStatus.tone(): TagTone = when (this) {
    RequestStatus.Paid -> TagTone.Success
    RequestStatus.Completed -> TagTone.Accent
    RequestStatus.AwaitingPayment -> TagTone.Warning
    RequestStatus.Expired, RequestStatus.Cancelled -> TagTone.Neutral
}

/** What the candidate sees for a paid request: a "Confirmed" label instead of "Paid". */
fun ServiceRequest.statusLabel(): String = when (status) {
    RequestStatus.Paid -> if (service == Service.MockInterview) "Confirmed" else "Paid · awaiting review"
    RequestStatus.AwaitingPayment -> "Payment pending"
    else -> status.label
}

@Composable
fun ServiceRequestScreen(onBack: () -> Unit, onBookAgain: (Service) -> Unit, vm: ServiceRequestViewModel = hiltViewModel()) {
    val state by vm.request.collectAsStateWithLifecycle()
    AppScaffold(title = "Your request", onBack = onBack) { padding ->
        when (val s = state) {
            Loaded.Loading -> LoadingState(Modifier.padding(padding))
            Loaded.Missing -> MessageState(
                title = "Request not found",
                message = "It may still be processing. Check Profile → My services in a minute.",
                modifier = Modifier.padding(padding),
            )
            is Loaded.Found -> RequestDetail(s.value, Modifier.padding(top = padding.calculateTopPadding()), onBookAgain)
        }
    }
}

@Composable
private fun RequestDetail(r: ServiceRequest, modifier: Modifier, onBookAgain: (Service) -> Unit) {
    val isInterview = r.service == Service.MockInterview
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.service.title, style = MaterialTheme.typography.titleMedium)
                    Text("with ${r.assessorName}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Tag(r.statusLabel(), tone = r.status.tone())
            }
            Spacer(Modifier.height(Spacing.sm))
            r.whenLabel()?.let { DetailLine("When", it) }
            DetailLine(if (isInterview) "Booking ID" else "Reference", r.reference)
            DetailLine("Name", r.name)
            r.entry?.let { DetailLine("Entry", it) }
        }

        when (r.status) {
            RequestStatus.AwaitingPayment -> InfoBanner(
                "Waiting for payment confirmation. If you've paid, this updates by itself within a few minutes — no need to pay again.",
                tone = TagTone.Warning, icon = Icons.Rounded.HourglassTop,
            )
            RequestStatus.Expired -> {
                InfoBanner("This request expired because payment wasn't completed in time. Nothing was charged.", tone = TagTone.Neutral)
                PrimaryButton("Start again", { onBookAgain(r.service) })
            }
            RequestStatus.Paid -> {
                if (r.slotConflict) {
                    InfoBanner(
                        "Your payment arrived after the slot was released and someone else booked it. Message your assessor on Telegram to pick another time — your payment is safe.",
                        tone = TagTone.Warning,
                    )
                }
                TelegramHandOff(r)
            }
            RequestStatus.Completed -> {
                r.telegram?.let { TelegramHandOff(r, compact = true) }
                r.staffNote?.let { NoteCard("Note from your assessor", it) }
            }
            RequestStatus.Cancelled -> {
                InfoBanner("This request was cancelled. If you were charged, your assessor will arrange a new slot or a refund.", tone = TagTone.Neutral)
                r.staffNote?.let { NoteCard("Note from your assessor", it) }
                r.telegram?.let { TelegramHandOff(r, compact = true) }
            }
        }
        Spacer(Modifier.height(Spacing.lg))
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun NoteCard(title: String, note: String) {
    AppCard {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(note, style = MaterialTheme.typography.bodyMedium)
    }
}

/** After payment: the assessor's Telegram handle and exactly what to send. */
@Composable
private fun TelegramHandOff(r: ServiceRequest, compact: Boolean = false) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val handle = r.telegram
    val isInterview = r.service == Service.MockInterview
    fun copy(text: String) = scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("SSB Prep", text))) }

    if (handle == null) {
        InfoBanner("Payment received. Your assessor's contact will appear here shortly. If it doesn't, write to support from Profile → Help.", tone = TagTone.Success)
        return
    }
    val message = if (isInterview) {
        "Hi, I've booked a mock interview on SSB Prep.\nBooking ID: ${r.reference}\nName: ${r.name}\nSlot: ${r.whenLabel().orEmpty()}\nMy PIQ form is attached."
    } else {
        "Hi, I've paid for a psych dossier analysis on SSB Prep.\nReference: ${r.reference}\nName: ${r.name}\nMy dossier PDF is attached."
    }
    val green = AppTheme.extended.accents.green
    if (!compact) {
        HeroCard(green.color.copy(alpha = 0.95f), green.color.copy(alpha = 0.7f)) {
            Icon(if (isInterview) Icons.Rounded.EventAvailable else Icons.Rounded.Description, null, tint = Color.White)
            Spacer(Modifier.height(Spacing.xs))
            Text(if (isInterview) "You're booked! 🎉" else "Payment received 🎉", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text(
                if (isInterview) "Next, message your assessor on Telegram with your booking ID and PIQ form."
                else "Next, send your dossier to your assessor on Telegram.",
                style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f),
            )
        }
    }
    AppCard {
        Text("Your assessor on Telegram", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(handle, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            IconButton(onClick = { copy(handle) }) { Icon(Icons.Rounded.ContentCopy, "Copy Telegram ID") }
        }
        Spacer(Modifier.height(Spacing.xs))
        if (isInterview) {
            Step(1, "Send your booking ID ${r.reference} and your filled PIQ form (PDF or photo).")
            Step(2, "Your assessor confirms and shares the call link for ${r.whenLabel() ?: "your slot"}.")
            Step(3, "Join on time from a quiet place, dressed as for the SSB interview.")
        } else {
            Step(1, "Put your TAT, WAT, SRT and SD answers in one PDF.")
            Step(2, "Name the file ${com.ssbprep.core.model.DOSSIER_FILE_NAME} (put your own name in place of Your_Name).")
            Step(3, "Send it with your reference ${r.reference}. Feedback comes back on Telegram.")
        }
        Spacer(Modifier.height(Spacing.sm))
        PrimaryButton("Open Telegram", leadingIcon = Icons.AutoMirrored.Rounded.Send, onClick = {
            copy(message)
            val uri = android.net.Uri.parse("https://t.me/" + handle.removePrefix("@"))
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
        Spacer(Modifier.height(Spacing.xs))
        SecondaryButton("Copy message to send", onClick = { copy(message) })
        Text(
            "Tip: \"Open Telegram\" also copies a ready-made message — just paste it in the chat.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text("$n.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(22.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---- My services -------------------------------------------------------------------------------

@HiltViewModel
class MyServicesViewModel @Inject constructor(repo: ServicesRepository) : ViewModel() {
    /** Expired requests (never paid) are hidden — nothing was charged. */
    val requests: StateFlow<List<ServiceRequest>?> = repo.myRequests()
        .map { list -> list.filter { it.status != RequestStatus.Expired } }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun MyServicesScreen(onBack: () -> Unit, onOpen: (ServiceRequest) -> Unit, onBook: (Service) -> Unit, vm: MyServicesViewModel = hiltViewModel()) {
    val list by vm.requests.collectAsStateWithLifecycle()
    AppScaffold(title = "My services", onBack = onBack) { padding ->
        val items = list
        when {
            items == null -> LoadingState(Modifier.padding(padding))
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (items.isEmpty()) {
                    item {
                        AppCard {
                            Text("Nothing booked yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Get a live mock interview or a review of your psych dossier from a recommended candidate.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(items, key = { it.service.code + it.id }) { r -> RequestRow(r, onClick = { onOpen(r) }) }
                item { SectionHeader("Book", modifier = Modifier.padding(top = Spacing.sm)) }
                item {
                    AppCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = Spacing.xs)) {
                        val accents = AppTheme.extended.accents
                        ListRow(Service.MockInterview.title, subtitle = "${Service.MockInterview.priceLabel} · 9:00 PM or 10:15 PM", icon = Icons.Rounded.RecordVoiceOver, accent = accents.green, onClick = { onBook(Service.MockInterview) })
                        ListRow(Service.DossierAnalysis.title, subtitle = "${Service.DossierAnalysis.priceLabel} · detailed feedback", icon = Icons.Rounded.Description, accent = accents.pink, onClick = { onBook(Service.DossierAnalysis) })
                    }
                }
            }
        }
    }
}

@Composable
fun RequestRow(r: ServiceRequest, onClick: () -> Unit, showCandidate: Boolean = false) {
    val accents = AppTheme.extended.accents
    val interview = r.service == Service.MockInterview
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.ssbprep.core.designsystem.component.IconBadge(
                if (interview) Icons.Rounded.RecordVoiceOver else Icons.Rounded.Description,
                tint = (if (interview) accents.green else accents.pink).color,
                container = (if (interview) accents.green else accents.pink).container,
            )
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(if (showCandidate) r.name else r.service.shortTitle, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(if (showCandidate) r.service.shortTitle else r.assessorName, r.whenLabel(), r.reference).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (r.status == RequestStatus.AwaitingPayment) CircularProgressIndicator(Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
            else Tag(if (showCandidate) r.status.label else r.statusLabel(), tone = r.status.tone())
        }
    }
}
