package com.zui.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/** Soft, low-cost animated aurora backdrop shared by the launch, lock and login flows. */
@Composable
internal fun AppAtmosphere(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val motion = rememberInfiniteTransition(label = "aurora-motion")
    val drift by motion.animateFloat(
        initialValue = -0.13f,
        targetValue = 0.13f,
        animationSpec = infiniteRepeatable(tween(11_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "aurora-drift",
    )
    val counterDrift by motion.animateFloat(
        initialValue = 0.12f,
        targetValue = -0.12f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "aurora-counter-drift",
    )
    val glow by motion.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3_200), RepeatMode.Reverse),
        label = "aurora-glow",
    )

    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(AppPalette.Background)
            val first = Offset(size.width * (0.18f + drift), size.height * 0.17f)
            val second = Offset(size.width * (0.91f + counterDrift), size.height * 0.72f)
            val radius = size.maxDimension * 0.77f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(AppPalette.Accent.copy(alpha = 0.20f * glow), Color(0xFF176C62).copy(alpha = 0.12f), Color.Transparent),
                    center = first,
                    radius = radius,
                ),
                radius = radius,
                center = first,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFF42A8A0).copy(alpha = 0.13f * glow), Color(0xFF4356A5).copy(alpha = 0.075f), Color.Transparent),
                    center = second,
                    radius = radius * 0.82f,
                ),
                radius = radius * 0.82f,
                center = second,
            )
            repeat(24) { index ->
                val x = ((index * 73 + 19) % 997) / 997f * size.width
                val y = ((index * 137 + 53) % 991) / 991f * size.height
                val twinkle = (sin(index + glow * PI).toFloat() + 1f) * 0.018f
                drawCircle(Color.White.copy(alpha = 0.015f + twinkle), 1.4f + (index % 3) * 0.45f, Offset(x, y))
            }
        }
        content()
    }
}

/** Compact animated Notepad glyph used across launch and navigation. */
@Composable
internal fun AppBrandMark(modifier: Modifier = Modifier, diameter: Dp = 72.dp) {
    val motion = rememberInfiniteTransition(label = "brand-mark")
    val rotation by motion.animateFloat(
        initialValue = -18f,
        targetValue = 342f,
        animationSpec = infiniteRepeatable(tween(9_500, easing = LinearEasing), RepeatMode.Restart),
        label = "brand-orbit",
    )
    val breathe by motion.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(2_100), RepeatMode.Reverse),
        label = "brand-breathe",
    )
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = this.size.minDimension * 0.43f
            drawCircle(AppPalette.Accent.copy(alpha = 0.08f), radius * breathe, center)
            drawCircle(AppPalette.Accent.copy(alpha = 0.25f), radius, center, style = Stroke(this.size.minDimension * 0.018f))
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(Color.Transparent, AppPalette.Accent.copy(alpha = 0.12f), AppPalette.Accent, Color(0xFF85D8E5), Color.Transparent),
                    center = center,
                ),
                startAngle = rotation,
                sweepAngle = 246f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = this.size.minDimension * 0.045f),
            )
            val angle = rotation * PI / 180.0
            val orbit = Offset(center.x + (kotlin.math.cos(angle) * radius).toFloat(), center.y + (sin(angle) * radius).toFloat())
            drawCircle(Color(0xFFBDF5D0), this.size.minDimension * 0.045f, orbit)
        }
        Surface(
            modifier = Modifier.size(diameter * 0.57f).scale(breathe),
            shape = CircleShape,
            color = AppPalette.SurfaceElevated.copy(alpha = 0.96f),
            border = androidx.compose.foundation.BorderStroke(1.dp, AppPalette.Accent.copy(alpha = 0.46f)),
            shadowElevation = 12.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.AutoStories, contentDescription = "Notepad", tint = AppPalette.Accent, modifier = Modifier.size(diameter * 0.29f))
            }
        }
    }
}

/** Animated opening moment instead of a static splash image; tap anywhere to skip. */
@Composable
internal fun AppLaunchScreen(onSkip: () -> Unit) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(110)
        revealed = true
    }
    AppAtmosphere {
        Box(Modifier.fillMaxSize().clickable(onClick = onSkip), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                AppBrandMark(diameter = 112.dp)
                Spacer(Modifier.height(26.dp))
                AnimatedVisibility(visible = revealed, enter = fadeIn(tween(600)) + slideInVertically(tween(560)) { it / 5 }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("NOTEPAD", color = AppPalette.TextPrimary, fontWeight = FontWeight.ExtraBold, style = androidx.compose.material3.MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(7.dp))
                        Text("A little space for everything on your mind.", color = AppPalette.TextMuted, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(27.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                            repeat(3) { index ->
                                val pulse by rememberInfiniteTransition(label = "launch-dots-$index").animateFloat(
                                    initialValue = 0.45f,
                                    targetValue = 1f,
                                    animationSpec = infiniteRepeatable(tween(620, delayMillis = index * 140), RepeatMode.Reverse),
                                    label = "launch-dot-$index",
                                )
                                Surface(Modifier.size(6.dp).scale(pulse), shape = CircleShape, color = AppPalette.Accent.copy(alpha = pulse)) { }
                            }
                        }
                    }
                }
            }
            Text(
                "TAP TO SKIP",
                Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp),
                color = AppPalette.TextMuted.copy(alpha = 0.72f),
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
            )
        }
    }
}
