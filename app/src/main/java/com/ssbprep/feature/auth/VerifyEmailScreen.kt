package com.ssbprep.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ssbprep.core.data.auth.AuthException
import com.ssbprep.core.data.auth.AuthRepository
import com.ssbprep.core.designsystem.component.IconBadge
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.SecondaryButton
import com.ssbprep.core.designsystem.component.TertiaryButton
import com.ssbprep.core.designsystem.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun VerifyEmailScreen(email: String, auth: AuthRepository) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var checking by remember { mutableStateOf(false) }
    var cooldown by remember { mutableIntStateOf(0) }

    LaunchedEffect(cooldown) { if (cooldown > 0) { delay(1000); cooldown-- } }
    // Poll quietly so the screen moves on by itself once the link is clicked.
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            runCatching { auth.checkVerified() }
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(
            Modifier.align(Alignment.Center).widthIn(max = 420.dp).fillMaxWidth().padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            IconBadge(Icons.Rounded.MarkEmailUnread, size = 72.dp)
            Spacer(Modifier.height(Spacing.xs))
            Text("Verify your email", style = MaterialTheme.typography.headlineMedium)
            Text(
                "We sent a verification link to\n$email\nOpen it, then come back here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.sm))
            PrimaryButton("I've verified my email", loading = checking, onClick = {
                scope.launch {
                    checking = true
                    val ok = runCatching { auth.checkVerified() }.getOrDefault(false)
                    checking = false
                    if (!ok) snackbar.showSnackbar("Not verified yet. Check your inbox and spam folder.")
                }
            })
            SecondaryButton(if (cooldown > 0) "Resend in ${cooldown}s" else "Resend email", enabled = cooldown == 0, onClick = {
                scope.launch {
                    try {
                        auth.resendVerification(); cooldown = 60
                        snackbar.showSnackbar("Verification email sent.")
                    } catch (e: AuthException) {
                        snackbar.showSnackbar(e.message ?: "Couldn't send email.")
                    }
                }
            })
            TertiaryButton("Use a different account", onClick = { scope.launch { auth.signOut() } })
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}
