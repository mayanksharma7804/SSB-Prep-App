package com.ssbprep.feature.practice

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.ssbprep.core.designsystem.theme.Accent
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.model.TestType

/** Each test has its own colour and icon across the app. */
@Composable
fun TestType.accent(): Accent = when (this) {
    TestType.TAT -> AppTheme.extended.accents.violet
    TestType.WAT -> AppTheme.extended.accents.teal
    TestType.SRT -> AppTheme.extended.accents.orange
    TestType.SDT -> AppTheme.extended.accents.pink
}

val TestType.icon: ImageVector
    get() = when (this) {
        TestType.TAT -> Icons.Rounded.Image
        TestType.WAT -> Icons.Rounded.TextFields
        TestType.SRT -> Icons.Rounded.Bolt
        TestType.SDT -> Icons.Rounded.EditNote
    }

val TestType.format: String
    get() = when (this) {
        TestType.TAT -> "12 pictures · 30 s view · 4 min write"
        TestType.WAT -> "60 words · 15 s each"
        TestType.SRT -> "60 situations · 30 min"
        TestType.SDT -> "5 headings · 15 min"
    }

data class Briefing(val title: String, val body: String, val points: List<String>)

fun TestType.briefing(timed: Boolean): Briefing = when (this) {
    TestType.TAT -> Briefing(
        "Thematic Apperception Test",
        if (timed) "You will see 12 pictures — 11 hazy pictures and one blank slide at the end. Each picture is shown for 30 seconds, then hidden. You then have 4 minutes to write a story."
        else "Look at each picture for as long as you like, then write your story at your own pace.",
        listOf(
            "Write what led to the situation, what is happening now, and how it ends.",
            "Give the story a clear hero who thinks, acts and solves the problem.",
            "For the blank slide, imagine your own picture and write a story on it.",
            "Keep it realistic and positive — about 10–12 lines.",
        ),
    )
    TestType.WAT -> Briefing(
        "Word Association Test",
        if (timed) "60 words appear one after another, each for 15 seconds. Write the first meaningful sentence that comes to your mind for each word."
        else "Go through the 60 words at your own pace and write a sentence for each.",
        listOf(
            "Be spontaneous — your first genuine thought is what counts.",
            "Write short, positive, practical sentences.",
            "Avoid preaching (\"should\", \"must\"); show action or observation.",
            "If you miss a word, leave it and move on to the next.",
        ),
    )
    TestType.SRT -> Briefing(
        "Situation Reaction Test",
        if (timed) "You have 30 minutes for 60 situations. Write how you would react in each — brief, practical and complete."
        else "Respond to the 60 situations at your own pace.",
        listOf(
            "Complete the action — don't stop at \"he will try\".",
            "Be practical and responsible; don't act like a superhero.",
            "Short responses are fine — aim to attempt as many as you can.",
            "Use Next and Back to move between situations.",
        ),
    )
    TestType.SDT -> Briefing(
        "Self Description Test",
        if (timed) "You have 15 minutes to write five short paragraphs under the headings below."
        else "Write five short paragraphs under these headings at your own pace.",
        listOf(
            "Be honest — mention real strengths and genuine areas to improve.",
            "Use examples rather than lists of adjectives.",
            "Keep it consistent with your PIQ form.",
        ),
    )
}
