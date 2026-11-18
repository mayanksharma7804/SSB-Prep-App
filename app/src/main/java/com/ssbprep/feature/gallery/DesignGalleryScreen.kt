package com.ssbprep.feature.gallery

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ssbprep.R
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.AppTextField
import com.ssbprep.core.designsystem.component.InfoBanner
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.SecondaryButton
import com.ssbprep.core.designsystem.component.SectionHeader
import com.ssbprep.core.designsystem.component.Tag
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.component.TertiaryButton
import com.ssbprep.core.designsystem.component.TimeBar
import com.ssbprep.core.designsystem.component.TimerRing
import com.ssbprep.core.designsystem.theme.Spacing

/** Debug-only catalogue of every design-system piece, plus the three logo concepts. */
@Composable
fun DesignGalleryScreen(onBack: () -> Unit) {
    AppScaffold(title = "Design system", onBack = onBack) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = padding.calculateTopPadding(), bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item { DebugTools() }
            item { SectionHeader("Logo — tri-service crest") }
            item {
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    LogoConcept("1 · Tri-service", R.drawable.ic_bg_triservice, R.drawable.ic_crest_fg)
                    LogoConcept("2 · Command blue", R.drawable.ic_launcher_background, R.drawable.ic_crest_fg)
                    LogoConcept("3 · Navy & gold", R.drawable.ic_bg_navy, R.drawable.ic_crest_fg_gold)
                }
            }
            item {
                // Large preview to judge detail.
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(220.dp).clip(RoundedCornerShape(56.dp))) {
                        Image(painterResource(R.drawable.ic_bg_triservice), null, Modifier.size(330.dp).align(Alignment.Center), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        Image(painterResource(R.drawable.ic_crest_fg), "Crest", Modifier.size(330.dp).align(Alignment.Center))
                    }
                }
            }
            item { SectionHeader("Colour") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Swatch(MaterialTheme.colorScheme.primary, "Primary")
                    Swatch(MaterialTheme.colorScheme.primaryContainer, "Container")
                    Swatch(MaterialTheme.colorScheme.background, "Background")
                    Swatch(MaterialTheme.colorScheme.surface, "Surface")
                    Swatch(MaterialTheme.colorScheme.onSurface, "Ink")
                }
            }
            item { SectionHeader("Type") }
            item {
                AppCard {
                    Text("Headline · Be the officer", style = MaterialTheme.typography.headlineMedium)
                    Text("Title · Thematic Apperception Test", style = MaterialTheme.typography.titleMedium)
                    Text("Body · Write a story with a clear hero, action and positive outcome.", style = MaterialTheme.typography.bodyMedium)
                    Text("Label · 30 S VIEW · 4 MIN WRITE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { SectionHeader("Buttons") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    PrimaryButton("Start test", {})
                    PrimaryButton("Processing", {}, loading = true)
                    SecondaryButton("Unlock for ₹50", {}, leadingIcon = Icons.Rounded.Lock)
                    TertiaryButton("Forgot password?", {})
                }
            }
            item { SectionHeader("Tags & banners") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Tag("Free", tone = TagTone.Accent)
                    Tag("Completed", tone = TagTone.Success)
                    Tag("Pending", tone = TagTone.Warning)
                    Tag("Locked", icon = Icons.Rounded.Lock)
                }
            }
            item { InfoBanner("Your slot is held while you complete payment.", icon = Icons.Rounded.Info) }
            item { InfoBanner("Payment received. Your interview is confirmed.", tone = TagTone.Success) }
            item { SectionHeader("Inputs") }
            item {
                var email by remember { mutableStateOf("") }
                var pass by remember { mutableStateOf("secret") }
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    AppTextField(email, { email = it }, "Email", leadingIcon = Icons.Rounded.Email)
                    AppTextField(pass, { pass = it }, "Password", isPassword = true, error = "At least 8 characters")
                }
            }
            item { SectionHeader("Timers") }
            item {
                AppCard {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TimerRing(remainingMillis = 183_000, progress = 0.76f, caption = "Write your story")
                    }
                    Spacer(Modifier.height(Spacing.md))
                    TimeBar(progress = 0.4f)
                }
            }
        }
    }
}

@Composable
private fun LogoConcept(label: String, @DrawableRes bg: Int, @DrawableRes fg: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(92.dp).clip(RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
            Image(painterResource(bg), null, modifier = Modifier.size(138.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            Image(painterResource(fg), contentDescription = label, modifier = Modifier.size(138.dp))
        }
        Spacer(Modifier.height(Spacing.xs))
        // Actual home-screen size (48dp) in a circle mask.
        Box(Modifier.size(48.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
            Image(painterResource(bg), null, modifier = Modifier.size(72.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            Image(painterResource(fg), null, modifier = Modifier.size(72.dp))
        }
        Spacer(Modifier.height(Spacing.xs))
        // Themed (monochrome) preview on a light chip
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(fg),
                contentDescription = null,
                modifier = Modifier.size(66.dp),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.onSecondaryContainer),
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Swatch(color: Color, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(color)
                .then(Modifier.background(Color.Transparent)),
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
