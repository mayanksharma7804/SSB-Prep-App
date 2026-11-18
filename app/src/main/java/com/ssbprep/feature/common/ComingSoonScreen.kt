package com.ssbprep.feature.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.runtime.Composable
import com.ssbprep.core.designsystem.component.AppScaffold
import com.ssbprep.core.designsystem.component.MessageState

/** Temporary placeholder for sections still being built in later milestones. */
@Composable
fun ComingSoonScreen(title: String, onBack: () -> Unit) {
    AppScaffold(title = title, onBack = onBack) { _ ->
        MessageState(
            title = "Coming very soon",
            message = "We're putting the finishing touches on $title.",
            icon = Icons.Rounded.Construction,
        )
    }
}
