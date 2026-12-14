package com.jhaiian.kate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.jhaiian.kate.ui.theme.LocalClintColors

private val ScrimFade = 16.dp
private const val ScrimAlpha = 0.94f

@Composable
fun StatusBarScrim(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val top = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    if (top <= 0.dp) return
    val color = LocalClintColors.current.background.copy(alpha = ScrimAlpha)
    val solidStop = top / (top + ScrimFade)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(top + ScrimFade)
            .background(
                Brush.verticalGradient(
                    0f to color,
                    solidStop to color,
                    1f to Color.Transparent
                )
            )
    )
}
