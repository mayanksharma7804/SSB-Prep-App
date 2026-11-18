package com.ssbprep.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ssbprep.R
import com.ssbprep.core.designsystem.component.AppTextField
import com.ssbprep.core.designsystem.component.BrandMark
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.theme.Spacing

@Composable
fun AuthScreen(onOpenLegal: () -> Unit = {}, vm: AuthViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var showReset by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(s.message, s.info) {
        (s.message ?: s.info)?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(Spacing.xl))
            BrandMark(size = 84.dp)
            Spacer(Modifier.height(Spacing.md))
            Text("SSB Prep", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Train like an officer. Think like one.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.lg))

            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = !s.isSignUp, onClick = { if (s.isSignUp) vm.toggleMode() }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Sign in") }
                    SegmentedButton(selected = s.isSignUp, onClick = { if (!s.isSignUp) vm.toggleMode() }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Create account") }
                }
                Spacer(Modifier.height(Spacing.xxs))

                GoogleButton(loading = s.googleLoading, enabled = !s.loading) { vm.google(context) }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = Spacing.xxs)) {
                    HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                    Text("  or with email  ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                }

                if (s.isSignUp) {
                    AppTextField(s.name, vm::onName, "Full name", leadingIcon = Icons.Rounded.Person, error = s.nameError)
                }
                AppTextField(s.email, vm::onEmail, "Email", leadingIcon = Icons.Rounded.Email, keyboardType = KeyboardType.Email, error = s.emailError)
                AppTextField(
                    s.password, vm::onPassword, "Password", leadingIcon = Icons.Rounded.Lock, isPassword = true,
                    error = s.passwordError,
                    supportingText = if (s.isSignUp) "At least 8 characters, with a letter and a number" else null,
                    imeAction = if (s.isSignUp) ImeAction.Next else ImeAction.Done,
                    onImeAction = if (s.isSignUp) null else vm::submit,
                )
                if (s.isSignUp) {
                    AppTextField(s.confirm, vm::onConfirm, "Confirm password", leadingIcon = Icons.Rounded.Lock, isPassword = true, error = s.confirmError, imeAction = ImeAction.Done, onImeAction = vm::submit)
                }
                if (!s.isSignUp) {
                    TextButton(onClick = { showReset = true }, modifier = Modifier.align(Alignment.End)) { Text("Forgot password?") }
                }
                PrimaryButton(if (s.isSignUp) "Create account" else "Sign in", vm::submit, loading = s.loading, enabled = !s.googleLoading)

                if (s.isSignUp) {
                    TextButton(onClick = onOpenLegal, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(
                            "By continuing you agree to our Terms and Privacy Policy",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xl))
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing))
    }

    if (showReset) {
        var email by rememberSaveable { mutableStateOf(s.email) }
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text("Reset password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("We'll email you a secure link to set a new password.", style = MaterialTheme.typography.bodyMedium)
                    AppTextField(email, { email = it }, "Email", keyboardType = KeyboardType.Email, imeAction = ImeAction.Done)
                }
            },
            confirmButton = { TextButton(onClick = { vm.resetPassword(email) { showReset = false } }) { Text("Send link") } },
            dismissButton = { TextButton(onClick = { showReset = false }) { Text("Cancel") } },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}

@Composable
private fun GoogleButton(loading: Boolean, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.medium,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Box(Modifier.size(22.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.White), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_google_g), null, Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(Spacing.sm))
        Text("Continue with Google", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}
