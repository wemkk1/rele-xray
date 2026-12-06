package com.veyro.vpn.ui.theme

import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

internal val LocalLiquidGlass = staticCompositionLocalOf { false }

@Composable
internal fun Modifier.glassRim(shape: Shape): Modifier {
    if (!LocalLiquidGlass.current) return this
    return border(
        width = 1.dp,
        brush = Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.50f), Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.24f))
        ),
        shape = shape
    )
}
