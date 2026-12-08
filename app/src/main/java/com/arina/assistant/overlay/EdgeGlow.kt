package com.arina.assistant.overlay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** The soft blue glow around the whole screen that shows Entrix is awake. Drawn over every app. */
@Composable
fun EdgeGlow() {
    val pulse by rememberInfiniteTransition(label = "g").animateFloat(
        .55f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse), label = "gp",
    )
    Canvas(Modifier.fillMaxSize()) {
        val c = Color(0xFF2F8CFF).copy(alpha = .55f * pulse)
        val t = 90.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(c, Color.Transparent), endY = t))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, c), startY = size.height - t))
        drawRect(Brush.horizontalGradient(listOf(c, Color.Transparent), endX = t))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c), startX = size.width - t))
    }
}
