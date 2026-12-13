package com.ssbprep.feature.services

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ssbprep.core.data.auth.AuthRepository
import com.ssbprep.core.data.services.ServicesRepository
import com.ssbprep.core.data.user.UserRepository
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.AppTextField
import com.ssbprep.core.designsystem.component.Avatar
import com.ssbprep.core.designsystem.component.HeroCard
import com.ssbprep.core.designsystem.component.InfoBanner
import com.ssbprep.core.designsystem.component.LoadingState
import com.ssbprep.core.designsystem.component.MessageState
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.Assessor
import com.ssbprep.core.model.ENTRY_TYPES
import com.ssbprep.core.model.Service
import com.ssbprep.core.model.Slots
import com.ssbprep.core.navigation.BookServiceRoute
import com.ssbprep.core.network.ApiException
import com.ssbprep.core.payments.CheckoutResult
import com.ssbprep.core.payments.RazorpayCheckout
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class BookForm(
    val assessorId: String? = null,
    val date: LocalDate? = null,
    val slot: String? = null,
    val name: String = "",
    val entry: String? = null,
    val busy: Boolean = false,
    val message: Pair<String, TagTone>? = null,
    /** Set once the order exists; the screen then navigates to the request page. */
    val openRequestId: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BookServiceViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: ServicesRepository,
    private val checkout: RazorpayCheckout,
    auth: AuthRepository,
    users: UserRepository,
) : ViewModel() {
    val service: Service = Service.from(savedState.toRoute<BookServiceRoute>().service)

    private val _form = MutableStateFlow(BookForm(name = auth.currentUser?.name.orEmpty()))
    val form: StateFlow<BookForm> = _form

    /** null while loading. */
    val assessors: StateFlow<List<Assessor>?> = repo.assessors(service)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Slots held by this user's own unpaid checkout stay selectable: paying again replaces that hold. */
    private val ownHolds = repo.myRequests()
        .map { list ->
            list.filter { it.service == Service.MockInterview && it.status == com.ssbprep.core.model.RequestStatus.AwaitingPayment }
                .mapNotNull { r -> runCatching { Slots.docId(r.assessorId, LocalDate.parse(r.date), r.slot!!) }.getOrNull() }
                .toSet()
        }
        .catch { emit(emptySet()) }

    val taken: StateFlow<Set<String>> = _form.map { it.assessorId }
        .flatMapLatest { id ->
            if (id == null || service != Service.MockInterview) flowOf(emptySet())
            else kotlinx.coroutines.flow.combine(repo.takenSlots(id, LocalDate.now(Slots.IST)), ownHolds) { all, mine -> all - mine }
                .catch { emit(emptySet()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    init {
        viewModelScope.launch {
            // Prefill from the profile, and auto-pick the assessor when there is only one.
            users.profile().first()?.let { p ->
                _form.update { f -> f.copy(name = p.name.ifBlank { f.name }, entry = f.entry ?: p.entryType) }
            }
        }
        viewModelScope.launch {
            val list = assessors.first { it != null }.orEmpty()
            if (list.size == 1) _form.update { it.copy(assessorId = list.first().id) }
        }
    }

    fun pickAssessor(id: String) = _form.update { it.copy(assessorId = id, date = null, slot = null, message = null) }
    fun pickDate(d: LocalDate) = _form.update { it.copy(date = d, slot = null, message = null) }
    fun pickSlot(s: String) = _form.update { it.copy(slot = s, message = null) }
    fun setName(n: String) = _form.update { it.copy(name = n.take(60), message = null) }
    fun setEntry(e: String) = _form.update { it.copy(entry = e) }
    fun consumedNavigation() = _form.update { it.copy(openRequestId = null) }

    fun validationError(f: BookForm): String? = when {
        f.assessorId == null -> "Choose an assessor."
        service == Service.MockInterview && (f.date == null || f.slot == null) -> "Pick a date and time."
        f.name.trim().length < 2 -> "Enter your full name."
        service == Service.MockInterview && f.entry == null -> "Choose your entry."
        else -> null
    }

    fun pay(activity: Activity) {
        val f = _form.value
        validationError(f)?.let { msg -> _form.update { it.copy(message = msg to TagTone.Warning) }; return }
        _form.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            val order = try {
                repo.createOrder(service, f.assessorId!!, f.name, f.date, f.slot, f.entry.takeIf { service == Service.MockInterview })
            } catch (e: ApiException) {
                _form.update { it.copy(busy = false, message = e.message.orEmpty() to TagTone.Warning, slot = if (e.code == "slot-taken") null else it.slot) }
                return@launch
            }
            when (val r = checkout.pay(activity, order, f.name.trim())) {
                is CheckoutResult.Success -> {
                    // Webhook is the safety net; a failure here still ends up "paid" within minutes.
                    runCatching { repo.confirmPayment(r.orderId, r.paymentId, r.signature) }
                    _form.update { it.copy(busy = false, openRequestId = order.requestId) }
                }
                CheckoutResult.Cancelled -> _form.update {
                    it.copy(busy = false, message = holdMessage() to TagTone.Neutral)
                }
                is CheckoutResult.Failed -> _form.update { it.copy(busy = false, message = r.message to TagTone.Warning) }
            }
        }
    }

    private fun holdMessage() =
        if (service == Service.MockInterview) "Payment cancelled. Your slot stays reserved for about 20 minutes — tap Pay to try again."
        else "Payment cancelled. Tap Pay to try again."
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookServiceScreen(onBack: () -> Unit, onOpenRequest: (Service, String) -> Unit, vm: BookServiceViewModel = hiltViewModel()) {
    val activity = LocalActivity.current
    val f by vm.form.collectAsStateWithLifecycle()
    val assessors by vm.assessors.collectAsStateWithLifecycle()
    val taken by vm.taken.collectAsStateWithLifecycle()
    val service = vm.service
    val isInterview = service == Service.MockInterview

    LaunchedEffect(f.openRequestId) {
        f.openRequestId?.let { vm.consumedNavigation(); onOpenRequest(service, it) }
    }

    AppScaffold(title = service.shortTitle, onBack = onBack) { padding ->
        val list = assessors
        when {
            list == null -> LoadingState(Modifier.padding(padding))
            list.isEmpty() -> MessageState(
                title = "Not available right now",
                message = "No assessor is taking ${service.shortTitle.lowercase()} requests at the moment. Please check back soon.",
                modifier = Modifier.padding(padding),
            )
            else -> Column(
                Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                ServiceHero(service)

                SectionHeader(if (list.size == 1) "Your assessor" else "1 · Choose your assessor")
                list.forEach { a -> AssessorCard(a, selected = a.id == f.assessorId, onClick = { vm.pickAssessor(a.id) }) }

                val assessor = list.firstOrNull { it.id == f.assessorId }
                if (isInterview && assessor != null) {
                    SectionHeader("Pick a date")
                    val dates = remember(assessor) { bookableDates(assessor) }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        items(dates, key = { it.toString() }) { d ->
                            val anyFree = assessor.slots.any { s -> isFree(assessor, d, s, taken) }
                            DateChip(d, selected = d == f.date, enabled = anyFree, onClick = { vm.pickDate(d) })
                        }
                    }
                    f.date?.let { d ->
                        SectionHeader("Pick a time (IST)")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            assessor.slots.forEach { s ->
                                val free = isFree(assessor, d, s, taken)
                                FilterChip(
                                    selected = s == f.slot,
                                    onClick = { vm.pickSlot(s) },
                                    enabled = free,
                                    label = { Text(if (free) Slots.label(s) else "${Slots.label(s)} · booked") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    ),
                                )
                            }
                        }
                    }
                }

                SectionHeader("Your details")
                AppTextField(
                    value = f.name,
                    onValueChange = vm::setName,
                    label = "Full name",
                    supportingText = if (isInterview) "As on your SSB call-up letter." else "Name your dossier file ${com.ssbprep.core.model.DOSSIER_FILE_NAME}",
                )
                if (isInterview) {
                    Text("Entry", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        ENTRY_TYPES.forEach { e -> FilterChip(selected = f.entry == e, onClick = { vm.setEntry(e) }, label = { Text(e) }) }
                    }
                }

                HowItWorks(service)
                if (com.ssbprep.BuildConfig.IS_BETA) {
                    InfoBanner(
                        "Beta version: payments here are test-only, no real money is charged. On the payment screen choose " +
                            "More Options → Cards → 4111 1111 1111 1111, expiry 12/30, CVV 123, then tap Success.",
                        tone = TagTone.Warning,
                    )
                }
                f.message?.let { (msg, tone) -> InfoBanner(msg, tone = tone) }
                PrimaryButton(
                    "Pay ${service.priceLabel}",
                    loading = f.busy,
                    enabled = vm.validationError(f) == null,
                    onClick = { activity?.let(vm::pay) },
                )
                Text(
                    "Secure payment by Razorpay (UPI, cards, net banking). Your assessor's Telegram contact appears here right after payment.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.lg))
            }
        }
    }
}

/** Dates the assessor works on, from today to the booking window, that still have a future slot. */
private fun bookableDates(a: Assessor): List<LocalDate> {
    val today = LocalDate.now(Slots.IST)
    return (0..Slots.BOOKING_WINDOW_DAYS).map { today.plusDays(it) }
        .filter { it.dayOfWeek.value in a.days }
        .filter { d -> a.slots.any { s -> leadOk(d, s) } }
}

private fun leadOk(d: LocalDate, s: String) = Slots.startOf(d, s).isAfter(Instant.now().plusSeconds(Slots.MIN_LEAD_HOURS * 3600))

private fun isFree(a: Assessor, d: LocalDate, s: String, taken: Set<String>) = leadOk(d, s) && Slots.docId(a.id, d, s) !in taken

@Composable
private fun ServiceHero(service: Service) {
    val accents = AppTheme.extended.accents
    val accent = if (service == Service.MockInterview) accents.green else accents.pink
    HeroCard(accent.color.copy(alpha = 0.95f), accent.color.copy(alpha = 0.7f)) {
        Icon(if (service == Service.MockInterview) Icons.Rounded.RecordVoiceOver else Icons.Rounded.Description, null, tint = Color.White)
        Spacer(Modifier.height(Spacing.xs))
        Text(service.title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Text(
            if (service == Service.MockInterview) "A live 1-on-1 interview in SSB style with a recommended candidate, followed by honest feedback."
            else "A recommended candidate reads your TAT, WAT, SRT and SD answers and tells you what they reveal — and what to fix.",
            style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f),
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(service.priceLabel, style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp), color = Color.White)
    }
}

@Composable
private fun AssessorCard(a: Assessor, selected: Boolean, onClick: () -> Unit) {
    val border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = border,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(Spacing.md), verticalAlignment = Alignment.Top) {
            Avatar(a.photoUrl, a.name.take(1).uppercase(), size = 52.dp)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(a.name, style = MaterialTheme.typography.titleMedium)
                if (a.credential.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Verified, null, tint = AppTheme.extended.accents.green.color, modifier = Modifier.padding(end = 4.dp).height(16.dp))
                        Text(a.credential, style = MaterialTheme.typography.labelLarge, color = AppTheme.extended.accents.green.color)
                    }
                }
                if (a.bio.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(a.bio, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (selected) Icon(Icons.Rounded.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

private val dowFmt = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
private val monFmt = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

@Composable
private fun DateChip(d: LocalDate, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val container = when {
        selected -> primary
        else -> MaterialTheme.colorScheme.surface
    }
    val content = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(64.dp).clickable(enabled = enabled, onClick = onClick),
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(d.format(dowFmt), style = MaterialTheme.typography.labelMedium, color = content)
            Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge, color = content)
            Text(if (enabled) d.format(monFmt) else "Full", style = MaterialTheme.typography.labelSmall, color = content)
        }
    }
}

@Composable
private fun HowItWorks(service: Service) {
    val steps = if (service == Service.MockInterview) listOf(
        "Pay securely — your slot is confirmed instantly.",
        "You'll see your assessor's Telegram ID. Message them your booking ID and your filled PIQ form.",
        "Join the interview at your slot on the call link they share. Feedback follows right after.",
    ) else listOf(
        "Pay securely.",
        "You'll see your assessor's Telegram ID. Send your psych dossier as one PDF with the file name shown, plus your reference number.",
        "Your assessor reviews it and sends detailed feedback on Telegram.",
    )
    AppCard {
        Text("How it works", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(Spacing.xs))
        steps.forEachIndexed { i, s ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(22.dp))
                Text(s, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
