package com.ssbprep.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.theme.Spacing

/** A section of a legal page: a heading with paragraphs and/or bullet points. */
private data class LegalSection(val heading: String, val paragraphs: List<String> = emptyList(), val bullets: List<String> = emptyList())

private const val UPDATED = "Last updated: 13 December 2026"

private val PRIVACY = listOf(
    LegalSection(
        "Privacy policy",
        listOf("This policy explains what the SSB Prep app (\"we\", \"the app\") collects, why, and the choices you have. We collect only what the app needs to work. We never sell your data and we don't show ads."),
    ),
    LegalSection(
        "What we collect",
        bullets = listOf(
            "Account: your name, email address and, if you sign in with Google, your Google profile photo link. Passwords are handled by Google Firebase Authentication; we never see them.",
            "Profile you choose to add: entry type, SSB date, height, weight, education and number of SSB attempts, and an optional profile photo (stored as a small image).",
            "Practice answers: your TAT, WAT, SRT and SDT answers and practice history are stored only on your phone and are not uploaded to us. If you download them (PDF or text), the file is saved on your phone, or shared only with the app you choose.",
            "Practice set purchases: Google Play (Play Store version) or Razorpay (other versions) processes the payment. We store which set you bought and the purchase or payment reference, linked to your account, so the set stays unlocked on any phone. We never receive your card, UPI or bank details.",
            "Mock interview and dossier analysis: Razorpay processes the payment. We store the order and payment reference, amount, your name, entry type, chosen assessor and interview slot. Your chosen assessor can see your name, entry and slot.",
            "Telegram: after you pay for a service, the app shows your assessor's Telegram username. Anything you send there (for example your PIQ form or dossier PDF) goes directly to the assessor through Telegram and is not stored by SSB Prep. Telegram's own privacy policy applies to those chats.",
            "App diagnostics: crash reports (Firebase Crashlytics) such as device model, Android version and app version. These don't include your answers or messages.",
            "Security checks: Firebase App Check and Google Play Integrity confirm requests come from the genuine app.",
        ),
    ),
    LegalSection(
        "How we use it",
        bullets = listOf(
            "To run your account and keep your purchases unlocked.",
            "To deliver the services you pay for and connect you with your assessor.",
            "To fix crashes and improve the app.",
            "To prevent fraud and abuse.",
        ),
    ),
    LegalSection(
        "Who processes it",
        listOf(
            "We use these service providers, each under their own privacy terms: Google (Firebase Authentication, Cloud Firestore, Crashlytics, App Check, Google Play), Cloudflare (our payment-verification server), Razorpay (payments) and Telegram (only if you contact your assessor). Defence news headlines are loaded from Google News.",
            "We share data with your chosen assessor as described above, and with authorities only when the law requires it.",
        ),
    ),
    LegalSection(
        "Security",
        listOf("All traffic is encrypted (HTTPS). Database access is restricted by security rules: you can read only your own data, and payment status can be changed only by our server after the payment provider confirms it."),
    ),
    LegalSection(
        "How long we keep it",
        listOf("We keep your account data until you delete your account. Payment and purchase records are kept as long as tax and accounting laws require, without your profile details."),
    ),
    LegalSection(
        "Your choices and rights",
        bullets = listOf(
            "Edit your profile any time in the app.",
            "Delete your account in the app: Profile → Delete account. This removes your profile and account.",
            "Ask us for a copy of your data or to correct it by writing to $SUPPORT_EMAIL.",
        ),
    ),
    LegalSection(
        "Children",
        listOf("The app is meant for SSB aspirants. If you are under 18, please use it with the consent of a parent or guardian, who should make any purchase."),
    ),
    LegalSection(
        "Changes",
        listOf("If we change this policy we will update it here with a new date, and tell you in the app about important changes."),
    ),
    LegalSection("Contact / grievances", listOf("Email $SUPPORT_EMAIL. We reply within 7 days.")),
)

private val TERMS = listOf(
    LegalSection("Terms of use", listOf("By using SSB Prep you agree to these terms.")),
    LegalSection(
        "Not an official app",
        listOf("SSB Prep is an independent preparation tool. It is not affiliated with, endorsed by or connected to the Indian Armed Forces, the Ministry of Defence or any Services Selection Board. Content is for practice and guidance only; always follow the official instructions in your call-up letter and on the official recruitment websites. We do not guarantee any result at the SSB."),
    ),
    LegalSection(
        "Your account",
        listOf("Keep your login safe and give accurate details. Don't misuse the app, try to access other people's data, copy or resell paid content, or interfere with the app's security."),
    ),
    LegalSection(
        "Practice sets",
        listOf(
            "Sets 1 and 2 are free. Each further set is a one-time purchase that unlocks that set's TAT, WAT and SRT on your account, on any phone you sign in to.",
            "In the Play Store version, payments and refunds follow Google Play's policies. In other versions the payment is made through Razorpay; for a problem with such a purchase, write to $SUPPORT_EMAIL within 7 days with the payment reference. If a purchase is refunded, the set is locked again.",
        ),
    ),
    LegalSection(
        "Mock interview and dossier analysis",
        bullets = listOf(
            "These are services delivered by independent assessors (recommended candidates), not by the Armed Forces. Their feedback is their personal opinion to help you prepare.",
            "After payment you contact your assessor on Telegram. For a mock interview, send your booking ID and PIQ form and join at your slot; for a dossier analysis, send your dossier as instructed in the app.",
            "If your assessor cancels or can't deliver the service, you get a new slot or a full refund.",
            "If you can't make your interview slot, tell your assessor on Telegram at least 12 hours before; they will try to give you another slot. A missed slot without notice may not be refunded.",
            "For refunds or problems, write to $SUPPORT_EMAIL within 7 days with your booking ID or reference. Approved refunds go back to the original payment method, usually within 5–7 working days.",
            "Be respectful in all communication. Assessors may end a session that becomes abusive, without a refund.",
        ),
    ),
    LegalSection(
        "Content",
        listOf("App content (text, practice sets, design and logo) belongs to SSB Prep or its licensors. You may use it for your own preparation only."),
    ),
    LegalSection(
        "Liability",
        listOf("The app is provided \"as is\". To the extent the law allows, our total liability for any claim is limited to the amount you paid us for the item concerned."),
    ),
    LegalSection(
        "Changes and law",
        listOf("We may update these terms; continuing to use the app means you accept the updated terms. These terms are governed by the laws of India."),
    ),
    LegalSection("Questions?", listOf("Write to $SUPPORT_EMAIL.")),
)

/** Privacy policy and terms, shown inside the app (no website needed). */
@Composable
fun LegalScreen(onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val sections = if (tab == 0) PRIVACY else TERMS
    AppScaffold(title = "Privacy & terms", onBack = onBack) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = padding.calculateTopPadding() + Spacing.xs, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = tab == 0, onClick = { tab = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Privacy policy") }
                    SegmentedButton(selected = tab == 1, onClick = { tab = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Terms of use") }
                }
            }
            item { Text(UPDATED, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(sections, key = { "$tab-${it.heading}" }) { s ->
                AppCard {
                    Text(s.heading, style = MaterialTheme.typography.titleMedium)
                    s.paragraphs.forEach {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                    s.bullets.forEach {
                        Spacer(Modifier.height(6.dp))
                        Row {
                            Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 2.dp))
                        }
                    }
                }
            }
        }
    }
}
