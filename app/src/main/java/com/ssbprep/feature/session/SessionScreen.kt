package com.ssbprep.feature.session

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.ssbprep.core.data.content.TatPicture
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppTextField
import com.ssbprep.core.designsystem.component.ConfettiBurst
import com.ssbprep.core.designsystem.component.ErrorState
import com.ssbprep.core.designsystem.component.IconBadge
import com.ssbprep.core.designsystem.component.InfoBanner
import com.ssbprep.core.designsystem.component.LoadingState
import com.ssbprep.core.designsystem.component.MessageState
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.SecondaryButton
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.component.TimeBar
import com.ssbprep.core.designsystem.component.TimerRing
import com.ssbprep.core.designsystem.component.formatClock
import com.ssbprep.core.designsystem.theme.Spacing
import com.ssbprep.core.model.Catalog
import com.ssbprep.core.model.PracticeMode
import com.ssbprep.core.model.TestType
import com.ssbprep.feature.practice.accent
import com.ssbprep.feature.practice.briefing
import com.ssbprep.feature.practice.icon
import java.io.File

@Composable
fun SessionScreen(
    onExit: () -> Unit,
    onReview: (attemptIds: List<Long>) -> Unit,
    onUnlock: (set: Int) -> Unit,
    vm: SessionViewModel = hiltViewModel(),
) {
    val s by vm.ui.collectAsStateWithLifecycle()
    var confirmExit by remember { mutableStateOf(false) }

    KeepScreenOn(s.phase == Phase.Running)
    // Paid content can't be screenshotted.
    SecureWindow(s.setNumber !in Catalog.FREE_SETS && s.phase == Phase.Running)

    // Intercept back only when there's something to lose (a running test, or a dossier midway);
    // otherwise the normal, smooth swipe-back animation applies.
    BackHandler(enabled = s.phase == Phase.Running || (s.phase == Phase.Briefing && s.testIndex > 0)) {
        vm.pause()
        confirmExit = true
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
    ) {
        when (s.phase) {
            Phase.Loading -> LoadingState()
            Phase.Error -> ErrorState(s.error ?: "Couldn't load this set.", onRetry = null)
            Phase.Locked -> MessageState(
                title = "Set ${s.setNumber} is locked",
                message = "Unlock Set ${s.setNumber} to practise its TAT, WAT and SRT.",
                icon = Icons.Rounded.Lock,
                actionLabel = "Unlock Set ${s.setNumber}",
                onAction = { onUnlock(s.setNumber) },
            )
            Phase.Briefing -> BriefingContent(s, onClose = { if (s.testIndex > 0) confirmExit = true else onExit() }, vm)
            Phase.Running -> RunningContent(s, vm, onPause = { vm.pause() })
            Phase.Done -> DoneContent(s, onDone = onExit, onReview = { onReview(s.results.map { it.attemptId }) })
        }

        if (s.paused && !confirmExit) {
            AlertDialog(
                onDismissRequest = {},
                icon = { Icon(Icons.Rounded.Pause, null) },
                title = { Text("Paused") },
                text = { Text("The clock is stopped. In the real SSB there are no pauses — try to finish in one go.") },
                confirmButton = { TextButton(onClick = vm::resume) { Text("Resume") } },
                dismissButton = { TextButton(onClick = { confirmExit = true }) { Text("Exit test") } },
                containerColor = MaterialTheme.colorScheme.surface,
            )
        }
        if (confirmExit) {
            AlertDialog(
                onDismissRequest = { confirmExit = false; vm.resume() },
                title = { Text("Exit this test?") },
                text = { Text("Your answers so far are saved to Practice history, but this attempt won't count as complete.") },
                confirmButton = { TextButton(onClick = { confirmExit = false; vm.saveAndExit(onExit) }) { Text("Exit", color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton(onClick = { confirmExit = false; vm.resume() }) { Text("Keep going") } },
                containerColor = MaterialTheme.colorScheme.surface,
            )
        }
    }
}

// --------------------------------------------------------------------------------------------
// Briefing

@Composable
private fun BriefingContent(s: SessionUi, onClose: () -> Unit, vm: SessionViewModel) {
    val test = s.test ?: return
    val accent = test.accent()
    val b = test.briefing(s.timed)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close") }
            Text(if (s.isDossier) "Full dossier · Set ${s.setNumber}" else "${test.code} · Set ${s.setNumber}", style = MaterialTheme.typography.titleMedium)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (s.isDossier) DossierStepper(s)
            if (s.isDossier && s.testIndex == 0) com.ssbprep.feature.practice.DossierTimeCard()
            s.genderNotice?.takeIf { s.testIndex == 0 && s.isDossier }?.let { InfoBanner(it, tone = TagTone.Warning) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(test.icon, tint = accent.color, container = accent.container, size = 56.dp)
                Spacer(Modifier.width(Spacing.md))
                Column {
                    Text(test.code, style = MaterialTheme.typography.labelLarge, color = accent.color)
                    Text(b.title, style = MaterialTheme.typography.headlineSmall)
                }
            }
            Text(b.body, style = MaterialTheme.typography.bodyLarge)
            AppCard {
                Text("Keep in mind", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(Spacing.xs))
                b.points.forEach { p ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = accent.color, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                        Spacer(Modifier.width(Spacing.xs))
                        Text(p, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (test == TestType.SDT) {
                AppCard {
                    Text("Headings", style = MaterialTheme.typography.titleSmall)
                    s.sdtHeadings.forEachIndexed { i, h -> Text("${i + 1}. $h", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
            if (!s.isDossier) {
                Text("Mode", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(s.mode == PracticeMode.Timed, { vm.setMode(PracticeMode.Timed) }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Timed (real SSB)") }
                    SegmentedButton(s.mode == PracticeMode.Normal, { vm.setMode(PracticeMode.Normal) }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Normal") }
                }
            }
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Type answers in the app", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (s.answerInApp) "Your answers are saved so you can review them later."
                            else "Write on paper, as in the real SSB. Keep a notebook and pen ready.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = s.answerInApp, onCheckedChange = vm::setAnswerInApp)
                }
            }
            Spacer(Modifier.height(Spacing.xs))
        }
        Box(Modifier.padding(Spacing.gutter)) {
            PrimaryButton("Start ${test.code}", vm::start, leadingIcon = Icons.Rounded.PlayArrow)
        }
    }
}

@Composable
private fun DossierStepper(s: SessionUi) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        s.tests.forEachIndexed { i, t ->
            val a = t.accent()
            val done = i < s.testIndex
            val current = i == s.testIndex
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.extraSmall)
                        .background(if (done || current) a.color else MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    t.code,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (current) a.color else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// --------------------------------------------------------------------------------------------
// Running

@Composable
private fun RunningContent(s: SessionUi, vm: SessionViewModel, onPause: () -> Unit) {
    val test = s.test ?: return
    val accent = test.accent()
    Column(Modifier.fillMaxSize()) {
        // Header: test, progress, pause
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(test.code, style = MaterialTheme.typography.titleMedium, color = accent.color)
            Spacer(Modifier.width(Spacing.xs))
            Text(
                when (test) {
                    TestType.SDT -> "Self description"
                    else -> "${s.itemIndex + 1} / ${s.itemCount}"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.weight(1f))
            if (s.timed && (test == TestType.SRT || test == TestType.SDT)) {
                Text(formatClock(s.remainingMs), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
                Spacer(Modifier.width(Spacing.xs))
            }
            IconButton(onClick = onPause) { Icon(Icons.Rounded.Pause, "Pause") }
        }
        if (s.timed) TimeBar(progress = s.progress, modifier = Modifier.padding(horizontal = Spacing.gutter))
        Spacer(Modifier.height(Spacing.sm))

        AnimatedContent(targetState = s.step to s.itemIndex, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "item", modifier = Modifier.weight(1f)) { _ ->
            when (s.step) {
                Step.TatView -> TatView(s, vm)
                Step.TatWrite -> TatWrite(s, vm)
                Step.Word -> WordItem(s, vm)
                Step.Situation -> SituationItem(s, vm)
                Step.Sdt -> SdtItem(s, vm)
            }
        }
    }
}

@Composable
private fun TatView(s: SessionUi, vm: SessionViewModel) {
    Column(Modifier.fillMaxSize().padding(horizontal = Spacing.gutter), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (s.timed) "Observe the picture" else "Observe the picture — take your time", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.sm))
        Box(
            Modifier.fillMaxWidth().weight(1f).clip(MaterialTheme.shapes.large).background(Color(0xFF111111)),
            contentAlignment = Alignment.Center,
        ) {
            when (val p = s.picture) {
                is TatPicture.Resource -> Image(painterResource(p.resId), "TAT picture ${s.itemIndex + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                is TatPicture.LocalFile -> AsyncImage(File(p.path), "TAT picture ${s.itemIndex + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                TatPicture.Blank, null -> Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
                    Text("Blank slide\nImagine your own picture", color = Color(0xFF6B7280), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Spacer(Modifier.height(Spacing.md))
        if (s.timed) {
            Text("Writing starts in ${formatClock(s.remainingMs)}", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(Spacing.md))
        } else {
            PrimaryButton("Start writing", vm::startWriting, leadingIcon = Icons.Rounded.Edit)
            Spacer(Modifier.height(Spacing.md))
        }
    }
}

@Composable
private fun TatWrite(s: SessionUi, vm: SessionViewModel) {
    val last = s.itemIndex >= s.itemCount - 1
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (s.timed) {
            TimerRing(remainingMillis = s.remainingMs, progress = s.progress, caption = "Write your story", size = if (s.answerInApp) 128.dp else 200.dp)
        } else {
            Text("Write your story", style = MaterialTheme.typography.headlineSmall)
        }
        if (s.answerInApp) {
            AppTextField(s.response, vm::onResponse, "Your story", singleLine = false, minLines = 8, imeAction = androidx.compose.ui.text.input.ImeAction.Default)
        } else {
            Text("Write in your notebook. The next picture appears automatically.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (!s.timed || s.answerInApp) {
            SecondaryButton(if (last) "Finish TAT" else if (s.timed) "Next picture now" else "Next picture", vm::next, leadingIcon = Icons.AutoMirrored.Rounded.ArrowForward)
        }
        Spacer(Modifier.height(Spacing.md))
    }
}

@Composable
private fun WordItem(s: SessionUi, vm: SessionViewModel) {
    val accent = TestType.WAT.accent()
    val pop by animateFloatAsState(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "pop")
    Column(Modifier.fillMaxSize().padding(horizontal = Spacing.gutter), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Text(
            s.prompt.uppercase(),
            style = MaterialTheme.typography.displayMedium.copy(fontSize = 44.sp, letterSpacing = 2.sp),
            color = accent.color,
            textAlign = TextAlign.Center,
            modifier = Modifier.scale(pop),
        )
        Spacer(Modifier.height(Spacing.md))
        if (s.timed) Text(formatClock(s.remainingMs), style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        if (s.answerInApp) {
            AppTextField(
                s.response, vm::onResponse, "Your sentence",
                imeAction = if (s.timed) androidx.compose.ui.text.input.ImeAction.Done else androidx.compose.ui.text.input.ImeAction.Next,
                onImeAction = if (s.timed) null else vm::next,
            )
            Spacer(Modifier.height(Spacing.sm))
        }
        if (!s.timed) {
            PrimaryButton(if (s.itemIndex >= s.itemCount - 1) "Finish WAT" else "Next word", vm::next, leadingIcon = Icons.AutoMirrored.Rounded.ArrowForward)
        }
        Spacer(Modifier.height(Spacing.md))
    }
}

@Composable
private fun SituationItem(s: SessionUi, vm: SessionViewModel) {
    val accent = TestType.SRT.accent()
    val last = s.itemIndex >= s.itemCount - 1
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        AppCard(containerColor = accent.container, border = false) {
            Text("Situation ${s.itemIndex + 1}", style = MaterialTheme.typography.labelLarge, color = accent.color)
            Spacer(Modifier.height(Spacing.xs))
            Text(s.prompt, style = MaterialTheme.typography.titleMedium.copy(lineHeight = 26.sp))
        }
        if (s.answerInApp) {
            AppTextField(s.response, vm::onResponse, "Your reaction", singleLine = false, minLines = 3, imeAction = androidx.compose.ui.text.input.ImeAction.Default)
        } else {
            Text("Write your reaction on paper, then move to the next situation.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SecondaryButton("Back", vm::previous, enabled = s.itemIndex > 0, leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack, modifier = Modifier.weight(1f))
            PrimaryButton(if (last) "Finish SRT" else "Next", vm::next, leadingIcon = if (last) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.ArrowForward, modifier = Modifier.weight(1f))
        }
        if (!last) TextButtonFinish("Finish SRT now") { vm.finishTest() }
    }
}

@Composable
private fun SdtItem(s: SessionUi, vm: SessionViewModel) {
    val accent = TestType.SDT.accent()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        if (!s.answerInApp) {
            InfoBanner("Write all five paragraphs on paper. Tap Finish when you're done.", tone = TagTone.Accent)
        }
        s.sdtHeadings.forEachIndexed { i, h ->
            Column {
                Text("${i + 1}. $h", style = MaterialTheme.typography.titleSmall, color = accent.color)
                if (s.answerInApp) {
                    Spacer(Modifier.height(6.dp))
                    AppTextField(s.sdtResponses.getOrElse(i) { "" }, { vm.onSdtResponse(i, it) }, "Your answer", singleLine = false, minLines = 3, imeAction = androidx.compose.ui.text.input.ImeAction.Default)
                }
            }
        }
        PrimaryButton("Finish SDT", vm::finishTest, leadingIcon = Icons.Rounded.CheckCircle)
        Spacer(Modifier.height(Spacing.md))
    }
}

@Composable
private fun TextButtonFinish(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onClick) { Text(label) }
    }
}

// --------------------------------------------------------------------------------------------
// Done

@Composable
private fun DoneContent(s: SessionUi, onDone: () -> Unit, onReview: () -> Unit) {
    val pop by animateFloatAsState(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow), label = "emoji")
    Box(Modifier.fillMaxSize()) {
        ConfettiBurst()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Spacer(Modifier.height(Spacing.xl))
            Text("🎉", fontSize = 88.sp, modifier = Modifier.scale(pop))
            Text(if (s.isDossier) "Hooray! Dossier complete" else "Well done!", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(
                if (s.isDossier) "You've completed TAT, WAT, SRT and SDT of Set ${s.setNumber} — just like Day 2 at the SSB."
                else "You've completed ${s.tests.first().code} Set ${s.setNumber}.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            AppCard {
                s.results.forEach { r ->
                    val a = r.test.accent()
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(r.test.icon, tint = a.color, container = a.container, size = 36.dp)
                        Spacer(Modifier.width(Spacing.sm))
                        Text(r.test.code, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(if (s.answerInApp) "${r.answered}/${r.total} answered" else "Done", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (s.answerInApp) SecondaryButton("Review my responses", onReview)
            PrimaryButton("Done", onDone)
        }
    }
}

// --------------------------------------------------------------------------------------------

@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun SecureWindow(on: Boolean) {
    val activity = LocalActivity.current ?: return
    DisposableEffect(on) {
        if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
