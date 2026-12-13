package com.ssbprep.feature.practice

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ssbprep.core.billing.BillingRepository
import com.ssbprep.core.billing.isInstalledFromPlay
import com.ssbprep.core.data.services.ServicesRepository
import com.ssbprep.core.network.ApiException
import com.ssbprep.core.payments.CheckoutResult
import com.ssbprep.core.payments.RazorpayCheckout
import dagger.hilt.android.qualifiers.ApplicationContext
import com.ssbprep.core.billing.PurchaseEvent
import com.ssbprep.core.data.user.UserRepository
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.ConfettiBurst
import com.ssbprep.core.designsystem.component.HeroCard
import com.ssbprep.core.designsystem.component.IconBadge
import com.ssbprep.core.designsystem.component.InfoBanner
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.TestType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UnlockViewModel @Inject constructor(
    @ApplicationContext context: android.content.Context,
    val billing: BillingRepository,
    users: UserRepository,
    private val services: ServicesRepository,
    private val checkout: RazorpayCheckout,
) : ViewModel() {
    val entitlements = users.entitlements().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Play copies use Play Billing (Google's rule for digital content); APK copies use Razorpay. */
    val viaPlay = isInstalledFromPlay(context)

    init { if (viaPlay) viewModelScope.launch { billing.loadProducts() } }

    /** Razorpay path. Returns a message to show, or null on success (the unlock arrives via entitlements). */
    suspend fun payWithRazorpay(activity: android.app.Activity, set: Int, name: String): Pair<String, TagTone>? {
        val order = try {
            services.createSetOrder(set)
        } catch (e: ApiException) {
            return e.message.orEmpty() to TagTone.Warning
        }
        return when (val r = checkout.pay(activity, order, name)) {
            is CheckoutResult.Success -> try {
                services.confirmPayment(r.orderId, r.paymentId, r.signature)
                null
            } catch (e: ApiException) {
                "Payment received. Set $set will unlock in a few minutes." to TagTone.Neutral
            }
            CheckoutResult.Cancelled -> null
            is CheckoutResult.Failed -> r.message to TagTone.Warning
        }
    }
}

@Composable
fun UnlockScreen(set: Int, onBack: () -> Unit, onStartPractice: () -> Unit, vm: UnlockViewModel = hiltViewModel()) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val prices by vm.billing.prices.collectAsStateWithLifecycle()
    val ent by vm.entitlements.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }
    val unlocked = ent?.isUnlocked(set) == true
    val userName = remember { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.displayName.orEmpty() }

    LaunchedEffect(Unit) {
        vm.billing.events.collect { e ->
            busy = false
            banner = when (e) {
                is PurchaseEvent.Unlocked -> null
                PurchaseEvent.Pending -> "Payment is pending. Set $set unlocks automatically once it completes." to TagTone.Warning
                PurchaseEvent.Cancelled -> null
                is PurchaseEvent.Failed -> e.message to TagTone.Warning
            }
        }
    }

    AppScaffold(title = "Unlock Set $set", onBack = onBack) { padding ->
        Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            if (unlocked) ConfettiBurst()
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                HeroCard(AppTheme.extended.heroStart, AppTheme.extended.heroEnd) {
                    Icon(Icons.Rounded.LockOpen, null, tint = Color.White)
                    Spacer(Modifier.height(Spacing.xs))
                    Text(if (unlocked) "Set $set is unlocked 🎉" else "Practice Set $set", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text(
                        if (unlocked) "TAT, WAT and SRT of Set $set are ready for you." else "One purchase unlocks all three tests of this set — forever.",
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f),
                    )
                    if (!unlocked) {
                        Spacer(Modifier.height(Spacing.md))
                        Text(prices[set] ?: "₹50", style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp), color = Color.White)
                        Text("one-time · no subscription", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                    }
                }
                AppCard {
                    listOf(
                        TestType.TAT to "11 new pictures + blank slide",
                        TestType.WAT to "60 new words",
                        TestType.SRT to "60 new situations",
                    ).forEach { (t, d) ->
                        val a = t.accent()
                        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(t.icon, tint = a.color, container = a.container, size = 36.dp)
                            Spacer(Modifier.width(Spacing.sm))
                            Column {
                                Text("${t.code} Set $set", style = MaterialTheme.typography.titleSmall)
                                Text(d, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                banner?.let { (msg, tone) -> InfoBanner(msg, tone = tone) }
                if (unlocked) {
                    PrimaryButton("Start practising", onStartPractice)
                } else {
                    if (!vm.viaPlay && com.ssbprep.BuildConfig.IS_BETA) {
                        InfoBanner(
                            "Beta version: test payment only, no real money. Choose More Options → Cards → 4111 1111 1111 1111, expiry 12/30, CVV 123, then tap Success.",
                            tone = TagTone.Warning,
                        )
                    }
                    PrimaryButton("Unlock for ${prices[set] ?: "₹50"}", loading = busy, onClick = {
                        val a = activity ?: return@PrimaryButton
                        busy = true
                        banner = null
                        scope.launch {
                            if (vm.viaPlay) {
                                vm.billing.buy(a, set)
                            } else {
                                banner = vm.payWithRazorpay(a, set, userName)
                                busy = false
                            }
                        }
                    })
                    Text(
                        if (vm.viaPlay) "Paid securely through Google Play. Bought on another device? Use Profile → Purchases → Restore."
                        else "Secure payment by Razorpay (UPI, cards, net banking). Your set stays unlocked on any phone you sign in to.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
