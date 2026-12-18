package com.example.pjmobile.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.pjmobile.ui.theme.FinMateThemeDefaults
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class SnowflakeParticle(
    val xFraction: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val speedPerSec: Float,
    val swayAmplitudeDp: Float,
    val swayFreq: Float,
    val phase: Float,
    val alpha: Float,
    val isCrystal: Boolean,
    val spinSpeed: Float,
)

/**
 * Hiệu ứng bông tuyết rơi mượt bằng Compose Canvas (không chặn thao tác chạm).
 */
@Composable
fun SnowfallOverlay(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    flakeCount: Int = 34,
) {
    if (!enabled) return

    val ext = FinMateThemeDefaults.colors
    val flakes = remember(flakeCount) {
        val rng = Random(20261225)
        List(flakeCount) { idx ->
            val isCrystal = idx % 4 == 0
            SnowflakeParticle(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                radiusDp = if (isCrystal) rng.nextFloat() * 3.2f + 4.4f else rng.nextFloat() * 2.4f + 1.8f,
                speedPerSec = if (isCrystal) rng.nextFloat() * 0.035f + 0.032f else rng.nextFloat() * 0.05f + 0.042f,
                swayAmplitudeDp = rng.nextFloat() * 14f + 6f,
                swayFreq = rng.nextFloat() * 1.1f + 0.5f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = if (isCrystal) rng.nextFloat() * 0.25f + 0.55f else rng.nextFloat() * 0.30f + 0.38f,
                isCrystal = isCrystal,
                spinSpeed = (rng.nextFloat() - 0.5f) * 1.2f,
            )
        }
    }

    var elapsedSeconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(enabled) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSeconds += dt
                }
                lastNanos = frameNanos
            }
        }
    }

    // Light mode uses icy-sky snow with crisp white core so flakes stay visible on white cards
    val flakeColor = if (ext.isDark) Color.White else Color(0xFF7CC6E8)
    val flakeCoreColor = if (ext.isDark) Color(0xFFE0F7FA) else Color.White

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        for (f in flakes) {
            val yFrac = (f.yOffset + elapsedSeconds * f.speedPerSec) % 1.08f - 0.04f
            val swayPx = sin(elapsedSeconds * f.swayFreq + f.phase) * f.swayAmplitudeDp.dp.toPx()
            val cx = (f.xFraction * w + swayPx + w) % w
            val cy = yFrac * h
            val r = f.radiusDp.dp.toPx()

            if (f.isCrystal) {
                val angle = f.phase + elapsedSeconds * f.spinSpeed
                drawCrystalSnowflake(
                    center = Offset(cx, cy),
                    radius = r,
                    rotationRad = angle,
                    color = flakeColor.copy(alpha = f.alpha),
                    strokeWidth = 1.25.dp.toPx(),
                )
            } else {
                drawCircle(
                    color = flakeColor.copy(alpha = f.alpha * 0.45f),
                    radius = r * 1.35f,
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = flakeCoreColor.copy(alpha = f.alpha),
                    radius = r * 0.78f,
                    center = Offset(cx, cy),
                )
            }
        }
    }
}

/**
 * Dây đèn Giáng sinh mảnh, lấp lánh nhẹ ở mép trên (Login / Dashboard).
 */
@Composable
fun ChristmasLightsGarland(
    modifier: Modifier = Modifier,
    bulbCount: Int = 9,
) {
    val transition = rememberInfiniteTransition(label = "xmas_lights")
    val twinkle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "twinkle",
    )

    val ext = FinMateThemeDefaults.colors
    val wireColor = if (ext.isDark) Color.White.copy(alpha = 0.22f) else Color(0xFF0F766E).copy(alpha = 0.22f)
    val bulbColors = remember {
        listOf(
            Color(0xFFEF4444), // Red
            Color(0xFFFBBF24), // Gold
            Color(0xFF10B981), // Pine green
            Color(0xFF38BDF8), // Ice blue
            Color(0xFFF59E0B), // Warm amber
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f) return@Canvas

        // Gentle scalloped cord
        val segments = 3
        val segW = w / segments
        val path = Path().apply {
            moveTo(0f, 3.dp.toPx())
            for (s in 0 until segments) {
                val x0 = s * segW
                val x1 = (s + 1) * segW
                quadraticTo(
                    x0 + segW / 2f,
                    h * 0.72f,
                    x1,
                    3.dp.toPx(),
                )
            }
        }
        drawPath(path = path, color = wireColor, style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round))

        // Glowing bulbs along the scallops
        for (i in 0 until bulbCount) {
            val t = (i + 0.5f) / bulbCount.toFloat()
            val x = t * w
            val localT = (t * segments) % 1f
            // Quadratic Bezier y(u) = (1-u)^2 y0 + 2(1-u)u y1 + u^2 y2
            val y0 = 3.dp.toPx()
            val y1 = h * 0.72f
            val u = localT
            val y = (1 - u) * (1 - u) * y0 + 2 * (1 - u) * u * y1 + u * u * y0 + 3.dp.toPx()

            val baseColor = bulbColors[i % bulbColors.size]
            val pulse = 0.55f + 0.45f * sin(twinkle + i * 0.9f)

            drawCircle(
                color = baseColor.copy(alpha = 0.25f * pulse),
                radius = 7.dp.toPx(),
                center = Offset(x, y),
            )
            drawCircle(
                color = baseColor.copy(alpha = 0.72f + 0.28f * pulse),
                radius = 3.1.dp.toPx(),
                center = Offset(x, y),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.75f * pulse),
                radius = 1.1.dp.toPx(),
                center = Offset(x - 0.8.dp.toPx(), y - 0.8.dp.toPx()),
            )
        }
    }
}

/**
 * Họa tiết bông tuyết & ngôi sao vàng tinh tế đặt làm nền bên trong thẻ Số dư Hero.
 */
@Composable
fun FestiveHeroBackdrop(
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Large soft crystal snowflakes at corners
        drawCrystalSnowflake(
            center = Offset(w * 0.88f, h * 0.22f),
            radius = 34.dp.toPx(),
            rotationRad = 0.25f,
            color = Color.White.copy(alpha = 0.11f),
            strokeWidth = 1.8.dp.toPx(),
        )
        drawCrystalSnowflake(
            center = Offset(w * 0.74f, h * 0.44f),
            radius = 16.dp.toPx(),
            rotationRad = 0.7f,
            color = Color.White.copy(alpha = 0.10f),
            strokeWidth = 1.3.dp.toPx(),
        )
        drawCrystalSnowflake(
            center = Offset(w * 0.12f, h * 0.88f),
            radius = 22.dp.toPx(),
            rotationRad = 0.4f,
            color = Color.White.copy(alpha = 0.08f),
            strokeWidth = 1.4.dp.toPx(),
        )

        // Champagne-gold 4-point sparkles
        drawFourPointStar(
            center = Offset(w * 0.67f, h * 0.18f),
            radius = 7.dp.toPx(),
            color = Color(0xFFFDE68A).copy(alpha = 0.55f),
        )
        drawFourPointStar(
            center = Offset(w * 0.92f, h * 0.52f),
            radius = 5.dp.toPx(),
            color = Color(0xFFFCD34D).copy(alpha = 0.45f),
        )
        drawFourPointStar(
            center = Offset(w * 0.55f, h * 0.34f),
            radius = 4.dp.toPx(),
            color = Color.White.copy(alpha = 0.35f),
        )
    }
}

private fun DrawScope.drawCrystalSnowflake(
    center: Offset,
    radius: Float,
    rotationRad: Float,
    color: Color,
    strokeWidth: Float,
) {
    for (arm in 0 until 6) {
        val angle = rotationRad + arm * (PI.toFloat() / 3f)
        val dx = cos(angle)
        val dy = sin(angle)
        val end = Offset(center.x + dx * radius, center.y + dy * radius)
        drawLine(color = color, start = center, end = end, strokeWidth = strokeWidth, cap = StrokeCap.Round)

        // Tiny crystal branches at 62% of arm length
        val branchStart = Offset(center.x + dx * radius * 0.60f, center.y + dy * radius * 0.60f)
        val branchLen = radius * 0.32f
        val leftAngle = angle - 0.62f
        val rightAngle = angle + 0.62f
        drawLine(
            color = color,
            start = branchStart,
            end = Offset(branchStart.x + cos(leftAngle) * branchLen, branchStart.y + sin(leftAngle) * branchLen),
            strokeWidth = strokeWidth * 0.8f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = branchStart,
            end = Offset(branchStart.x + cos(rightAngle) * branchLen, branchStart.y + sin(rightAngle) * branchLen),
            strokeWidth = strokeWidth * 0.8f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    radius: Float,
    color: Color,
) {
    val inner = radius * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x + inner * 0.35f, center.y - inner * 0.35f, center.x + radius, center.y)
        quadraticTo(center.x + inner * 0.35f, center.y + inner * 0.35f, center.x, center.y + radius)
        quadraticTo(center.x - inner * 0.35f, center.y + inner * 0.35f, center.x - radius, center.y)
        quadraticTo(center.x - inner * 0.35f, center.y - inner * 0.35f, center.x, center.y - radius)
        close()
    }
    drawPath(path = path, color = color)
}
