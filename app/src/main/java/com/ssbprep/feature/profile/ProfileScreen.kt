package com.ssbprep.feature.profile

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ssbprep.BuildConfig
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.Avatar
import com.ssbprep.core.designsystem.component.ConfirmDialog
import com.ssbprep.core.designsystem.component.ListRow
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.TabScreen
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.designsystem.theme.ThemeMode

const val LEGAL_URL = "https://ssb-prep-app.web.app/privacy"
/** TODO(owner): set the public support address shown to users before release. */
const val SUPPORT_EMAIL = "avnishrana797@gmail.com"

@Composable
fun ProfileScreen(
    onOpenGallery: () -> Unit,
    onComingSoon: (String) -> Unit,
    onMyServices: () -> Unit,
    onPhysicals: () -> Unit,
    onAssessorPanel: () -> Unit,
    vm: ProfileViewModel = hiltViewModel(),
) {
    val s by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val accents = AppTheme.extended.accents

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::changePhoto) }

    Box {
        TabScreen(title = "Profile") {
            item {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            Avatar(s.avatar ?: s.user?.photoUrl, s.user?.initial ?: "S", size = 64.dp)
                            Box(
                                Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (s.uploadingPhoto) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                else Icon(Icons.Rounded.CameraAlt, "Change photo", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                            }
                        }
                        Spacer(Modifier.width(Spacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(s.user?.name?.ifBlank { null } ?: s.user?.firstName ?: "", style = MaterialTheme.typography.titleLarge)
                            Text(s.user?.email ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.size(Spacing.sm))
                    TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Change profile photo")
                    }
                }
            }
            item { SectionHeader("Your SSB") }
            item {
                Group {
                    ListRow("Physicals & education", subtitle = "Height, weight, attempts", icon = Icons.Rounded.Straighten, accent = accents.teal, onClick = onPhysicals)
                    ListRow("My services", subtitle = "Interview bookings & dossier reviews", icon = Icons.Rounded.EventAvailable, accent = accents.green, onClick = onMyServices)
                    ListRow(
                        "Purchases",
                        subtitle = "${s.entitlements.openSetCount} of 6 sets open · tap to restore",
                        icon = Icons.Rounded.Receipt, accent = accents.violet,
                        onClick = vm::restorePurchases,
                    )
                    if (s.role.isStaff) {
                        ListRow("Assessor panel", subtitle = "Bookings & dossiers assigned to you", icon = Icons.Rounded.AdminPanelSettings, accent = accents.army, onClick = onAssessorPanel)
                    }
                }
            }
            item { SectionHeader("App") }
            item {
                Group {
                    ListRow("Appearance", subtitle = when (s.settings.themeMode) { ThemeMode.System -> "System default"; ThemeMode.Light -> "Light"; ThemeMode.Dark -> "Dark" }, icon = Icons.Rounded.DarkMode, accent = accents.navy, onClick = { dialog = "theme" })
                    ListRow("Test sounds", subtitle = "Beep when a new picture or word appears", icon = Icons.Rounded.VolumeUp, accent = accents.orange, trailing = {
                        Switch(checked = s.settings.soundOn, onCheckedChange = vm::setSound)
                    })
                    ListRow("Help & support", subtitle = SUPPORT_EMAIL.ifBlank { null }, icon = Icons.AutoMirrored.Rounded.HelpOutline, accent = accents.sky, onClick = {
                        if (SUPPORT_EMAIL.isBlank()) onComingSoon("Help & support")
                        else runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, "mailto:$SUPPORT_EMAIL?subject=SSB%20Prep%20support".toUri())) }
                    })
                    ListRow("Privacy & terms", icon = Icons.Rounded.Policy, accent = accents.blue, onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, LEGAL_URL.toUri())) }
                    })
                    if (BuildConfig.DEBUG) ListRow("Design system", subtitle = "Debug only", icon = Icons.Rounded.Brush, accent = accents.pink, onClick = onOpenGallery)
                }
            }
            item {
                Group {
                    ListRow("Sign out", icon = Icons.AutoMirrored.Rounded.Logout, accent = accents.blue, onClick = { dialog = "signout" })
                    ListRow("Delete account", icon = Icons.Rounded.DeleteOutline, accent = accents.army, onClick = { dialog = "delete" })
                }
            }
            item {
                Text(
                    "SSB Prep ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally),
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    when (dialog) {
        "theme" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Appearance") },
            text = {
                Column {
                    listOf(ThemeMode.System to "System default", ThemeMode.Light to "Light", ThemeMode.Dark to "Dark").forEach { (m, l) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = s.settings.themeMode == m, onClick = { vm.setTheme(m); dialog = null })
                            Text(l)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Done") } },
            containerColor = MaterialTheme.colorScheme.surface,
        )
        "signout" -> ConfirmDialog("Sign out?", "Your practice history on this device will be cleared. Purchases stay with your account.", "Sign out", { dialog = null; vm.signOut() }, { dialog = null })
        "delete" -> ConfirmDialog(
            "Delete account permanently?",
            "This deletes your profile, uploads and practice data, and cancels upcoming bookings. Purchased sets can't be restored after deletion. This can't be undone.",
            "Delete", { dialog = null; vm.deleteAccount() }, { dialog = null }, destructive = true,
        )
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    AppCard(contentPadding = PaddingValues(Spacing.xs)) { content() }
}
