package com.ssbprep.feature.learn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ssbprep.core.designsystem.component.AppCard
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.InfoBanner
import com.ssbprep.core.designsystem.component.PrimaryButton
import com.ssbprep.core.designsystem.component.SecondaryButton
import com.ssbprep.core.designsystem.component.TagTone
import com.ssbprep.core.designsystem.theme.Accent
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.Spacing

private data class Olq(val name: String, val factor: Int, val action: String)

private val FACTORS = listOf(
    "Factor I · Planning & organising",
    "Factor II · Social adjustment",
    "Factor III · Social effectiveness",
    "Factor IV · Dynamic",
)

private val OLQS = listOf(
    Olq("Effective intelligence", 0, "Solve two practical \"what would you do?\" problems every day."),
    Olq("Reasoning ability", 0, "Read one editorial daily and summarise its argument in three points."),
    Olq("Organising ability", 0, "Plan your whole week every Sunday and review it each night."),
    Olq("Power of expression", 0, "Speak for two minutes on a random topic in front of a mirror daily."),
    Olq("Social adaptability", 1, "Start a conversation with one new person every day."),
    Olq("Cooperation", 1, "Volunteer to help someone with their task this week."),
    Olq("Sense of responsibility", 1, "Finish every pending task without being reminded."),
    Olq("Initiative", 2, "Be the first to volunteer in any group activity this week."),
    Olq("Self-confidence", 2, "Do one thing daily that you've been avoiding out of hesitation."),
    Olq("Speed of decision", 2, "Make small daily choices within five seconds."),
    Olq("Ability to influence the group", 2, "Persuade a friend to adopt a good habit using logic, not pressure."),
    Olq("Liveliness", 2, "Keep your energy and humour up during long or boring tasks."),
    Olq("Determination", 3, "Finish every workout or study session you start, however tired."),
    Olq("Courage", 3, "Admit a mistake openly, or take on a physical challenge."),
    Olq("Stamina", 3, "Add ten minutes to your daily run or study session each week."),
)

private val LEVELS = listOf("Low", "Medium", "High")

@Composable
fun OlqAssessmentScreen(onBack: () -> Unit) {
    val ratings = rememberSaveable(saver = androidx.compose.runtime.saveable.listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        mutableStateListOf<Int>().apply { repeat(OLQS.size) { add(-1) } }
    }
    var showResult by rememberSaveable { mutableStateOf(false) }
    val answered = ratings.count { it >= 0 }
    val amber = AppTheme.extended.accents.amber

    AppScaffold(title = if (showResult) "Your OLQ profile" else "Rate your OLQs", onBack = { if (showResult) showResult = false else onBack() }) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = padding.calculateTopPadding(), bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (!showResult) {
                item {
                    Text("Be honest — this is for you. Rate where you are today, not where you want to be.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Spacing.xs))
                    LinearProgressIndicator(progress = { answered / OLQS.size.toFloat() }, modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraSmall), color = amber.color, trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {})
                    Text("$answered of ${OLQS.size} rated", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
                FACTORS.forEachIndexed { f, title ->
                    item { Text(title, style = MaterialTheme.typography.titleSmall, color = amber.color, modifier = Modifier.padding(top = Spacing.sm)) }
                    OLQS.withIndex().filter { it.value.factor == f }.forEach { (i, q) ->
                        item {
                            AppCard {
                                Text(q.name, style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(Spacing.xs))
                                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                    LEVELS.forEachIndexed { l, label ->
                                        SegmentedButton(ratings[i] == l, { ratings[i] = l }, SegmentedButtonDefaults.itemShape(l, LEVELS.size)) { Text(label) }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(Spacing.xs))
                    PrimaryButton(if (answered < OLQS.size) "Rate all ${OLQS.size} to see your profile" else "See my profile", { showResult = true }, enabled = answered == OLQS.size)
                }
            } else {
                item { ResultSummary(ratings, amber) }
                FACTORS.forEachIndexed { f, title ->
                    item {
                        val idx = OLQS.indices.filter { OLQS[it].factor == f }
                        val score = idx.sumOf { ratings[it] }.toFloat() / (idx.size * 2)
                        AppCard {
                            Text(title, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(progress = { score }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.extraSmall), color = barColor(score), trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {})
                            idx.filter { ratings[it] == 0 }.forEach { i ->
                                Spacer(Modifier.height(Spacing.xs))
                                Text("${OLQS[i].name}: ${OLQS[i].action}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                item {
                    Box(Modifier.padding(top = Spacing.xs)) {
                        SecondaryButton("Rate again", { ratings.indices.forEach { ratings[it] = -1 }; showResult = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultSummary(ratings: List<Int>, accent: Accent) {
    val lows = ratings.count { it == 0 }
    val highs = ratings.count { it == 2 }
    val (title, msg, tone) = when {
        lows >= 4 -> Triple("Build your foundation", "Several qualities need work. Pick the two lowest and act on them daily for a month — small, consistent steps change these.", TagTone.Warning)
        highs >= 9 -> Triple("Strong profile", "You see strong alignment with the OLQs. Keep it consistent under stress — the SSB looks at you over five days.", TagTone.Success)
        else -> Triple("Good base, room to grow", "You're in a solid middle zone. Focus on Factor I (thinking clearly) and Factor III (leading the group) to lift your overall profile.", TagTone.Accent)
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = accent.color)
        InfoBanner(msg, tone = tone)
        Text("Remember: OLQs are assessed through what you do, not what you claim. Use this as a guide for daily habits.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun barColor(score: Float) = when {
    score < 0.4f -> AppTheme.extended.danger
    score < 0.7f -> AppTheme.extended.warning
    else -> AppTheme.extended.success
}

private fun <T> List<T>.toMutableStateList() = mutableStateListOf<T>().also { it.addAll(this) }
