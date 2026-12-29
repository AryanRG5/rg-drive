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
import com.drdisagree.teledrive.resources.hom_nexora_logo
import org.jetbrains.compose.resources.painterResource

/**
 * RG Drive HOM Nexora brand logo, ek alag component taake har main jagah
 * (home top bar corner/title ke saath, storage banner, About) ek jaisa,
 * sahi adjust hua logo lage — gol konay, halki border, koi stretch nahi.
 */
@Composable
fun RgBrandLogo(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    cornerRadius: Dp = 10.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    Image(
        painter = painterResource(Res.drawable.hom_nexora_logo),
        contentDescription = "HOM Nexora Technology",
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    )
}
