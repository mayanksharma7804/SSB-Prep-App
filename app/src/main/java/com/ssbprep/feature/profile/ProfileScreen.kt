package com.ssbprep.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ssbprep.BuildConfig
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.ListRow
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.TabScreen
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing

@Composable
fun ProfileScreen(
    name: String = "Mayank Sharma",
    email: String = "you@example.com",
    onOpenGallery: () -> Unit = {},
    onNavigate: (String) -> Unit = {},
) {
    TabScreen(title = "Profile") {
        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                        Text(name.take(1), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(Spacing.md))
                    Column {
                        Text(name, style = MaterialTheme.typography.titleLarge)
                        Text(email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { SectionHeader("Your SSB") }
        item {
            Group {
                ListRow("Physicals & education", subtitle = "Height, weight, attempts", icon = Icons.Rounded.Straighten, onClick = { onNavigate("details") })
                ListRow("My services", subtitle = "Interview bookings & dossier reviews", icon = Icons.Rounded.EventAvailable, onClick = { onNavigate("services") })
                ListRow("Purchases", subtitle = "Unlocked sets · restore purchases", icon = Icons.Rounded.Receipt, onClick = { onNavigate("purchases") })
            }
        }
        item { SectionHeader("App") }
        item {
            Group {
                ListRow("Appearance", subtitle = "System default", icon = Icons.Rounded.DarkMode, onClick = { onNavigate("appearance") })
                ListRow("Reminders", subtitle = "Daily practice nudge", icon = Icons.Rounded.Notifications, onClick = { onNavigate("reminders") })
                ListRow("Help & support", icon = Icons.Rounded.HelpOutline, onClick = { onNavigate("help") })
                ListRow("Privacy & terms", icon = Icons.Rounded.Policy, onClick = { onNavigate("legal") })
                if (BuildConfig.DEBUG) {
                    ListRow("Design system", subtitle = "Debug only", icon = Icons.Rounded.Brush, onClick = onOpenGallery)
                }
            }
        }
        item {
            Group {
                ListRow("Sign out", icon = Icons.Rounded.Logout, onClick = { onNavigate("signout") })
                ListRow(
                    "Delete account",
                    icon = Icons.Rounded.DeleteOutline,
                    iconTint = AppTheme.extended.danger,
                    iconContainer = MaterialTheme.colorScheme.surfaceVariant,
                    onClick = { onNavigate("delete") },
                )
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
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    AppCard(contentPadding = PaddingValues(Spacing.xs)) { content() }
}
