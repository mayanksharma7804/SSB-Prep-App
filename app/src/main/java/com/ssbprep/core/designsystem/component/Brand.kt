package com.ssbprep.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ssbprep.R

/** The app crest on its tri-service background, as used for the launcher icon. */
@Composable
fun BrandMark(modifier: Modifier = Modifier, size: Dp = 72.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.27f)), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_bg_triservice), null, Modifier.size(size * 1.5f), contentScale = ContentScale.Crop)
        Image(painterResource(R.drawable.ic_crest_fg), "SSB Prep", Modifier.size(size * 1.5f))
    }
}
