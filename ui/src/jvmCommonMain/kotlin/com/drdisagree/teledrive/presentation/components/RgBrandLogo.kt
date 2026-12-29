package com.drdisagree.teledrive.presentation.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.h_drive_logo
import org.jetbrains.compose.resources.painterResource

/**
 * H Drive logo (approved logo2), one shared component for the home top bar
 * and About, with rounded corners and no stretching. The storage banner
 * intentionally has no logo.
 */
@Composable
fun RgBrandLogo(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    cornerRadius: Dp = 10.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    Image(
        painter = painterResource(Res.drawable.h_drive_logo),
        contentDescription = "H Drive",
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    )
}
