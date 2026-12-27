package com.todoapp.voice.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val HILL_VIEW_W = 412f
private const val HILL_VIEW_H = 224f
private const val START_X = 34f
private const val FINISH_X = 356f
private const val FLAG_X = 374f

private val STRIPE_OFFSETS = floatArrayOf(0f, 14f, 32f, 48f, 68f, 92f)
private val STRIPE_WOBBLES = floatArrayOf(0f, 1.4f, -1.1f, 1.6f, -1.2f, 1.0f)

private fun ultraSmoothEase(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    val s = c * c * (3f - 2f * c)
    return 1f - (1f - s).pow(1.75f)
}

private fun fgHillY(x: Float, phase: Float): Float =
    104f + sin(x * 0.0155f + phase) * 8.2f + cos(x * 0.0265f - phase * 0.65f) * 3.8f

private fun fgHillSlope(x: Float, phase: Float): Float =
    cos(x * 0.0155f + phase) * 8.2f * 0.0155f - sin(x * 0.0265f - phase * 0.65f) * 3.8f * 0.0265f

private fun midHillY(x: Float, phase: Float): Float =
    84f + sin(x * 0.0125f + phase * 0.55f + 1.8f) * 9.5f + cos(x * 0.021f - phase * 0.35f) * 3.8f

private fun farHillY(x: Float, phase: Float): Float =
    66f + sin(x * 0.0105f + phase * 0.25f + 4.1f) * 10.2f + cos(x * 0.018f) * 3.0f

private fun progressToX(p: Float): Float = START_X + p.coerceIn(0f, 1f) * (FINISH_X - START_X)

/**
 * Crisp light-only 160×160 matte paper tooth texture (zero dark/brown texels).
 * Tiled exclusively over hills for the clean T3 Layered Cut-Paper look,
 * leaving the sky behind task text completely solid and readable.
 */
private val PAPER_TEXTURE_BITMAP: ImageBitmap by lazy {
    val size = 160
    val pixels = IntArray(size * size)
    var seed = 707L
    fun rand(): Float {
        seed = (seed * 16807L) % 2147483647L
        return (seed - 1L).toFloat() / 2147483646f
    }
    for (i in pixels.indices) {
        val n = rand()
        if (n > 0.44f) {
            val alpha = (((n - 0.44f) / 0.56f) * 34f).toInt().coerceIn(0, 36)
            pixels[i] = (alpha shl 24) or 0xFFFDF8
        } else {
            pixels[i] = 0
        }
    }
    Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private val PAPER_SHADER_BRUSH: ShaderBrush by lazy {
    ShaderBrush(
        ImageShader(
            image = PAPER_TEXTURE_BITMAP,
            tileModeX = TileMode.Repeated,
            tileModeY = TileMode.Repeated,
        ),
    )
}

/**
 * Cached hill geometry rebuilt ONLY when hillPhase changes, keeping forward riding
 * and the infinite finish-line celebration completely allocation-free at 120Hz.
 */
private class HillPathCache {
    var phase: Float = Float.NaN
    val farArea = Path()
    val midArea = Path()
    val midLower = Path()
    val fgArea = Path()
    val stripes = Array(6) { Path() }
    val seams = Array(6) { Path() }

    fun ensure(targetPhase: Float) {
        if (abs(phase - targetPhase) < 0.0001f) return
        phase = targetPhase
        fillAreaPath(farArea, ::farHillY, targetPhase, 0f, 0f)
        fillAreaPath(midArea, ::midHillY, targetPhase, 0f, 0f)
        fillAreaPath(midLower, ::midHillY, targetPhase, 18f, 1.3f)
        fillAreaPath(fgArea, ::fgHillY, targetPhase, 0f, 0f)
        for (i in 0 until 6) {
            fillAreaPath(stripes[i], ::fgHillY, targetPhase, STRIPE_OFFSETS[i], STRIPE_WOBBLES[i])
            if (i > 0) {
                fillLinePath(seams[i], ::fgHillY, targetPhase, STRIPE_OFFSETS[i], STRIPE_WOBBLES[i])
            }
        }
    }
}

private class DynamicPaths {
    val flagRect = Path()
    val cone = Path()
    val frame = Path()
    val shorts = Path()
    val jersey = Path()
    val arm = Path()
    val leftArm = Path()
    val rightArm = Path()
    val helmet = Path()
    val smile = Path()
    val moonPaint = Paint()
}

@Composable
fun SkyBackdropCanvas(
    palette: SkyPalette,
    modifier: Modifier = Modifier,
) {
    val moonPaint = remember { Paint() }
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val sx = w / SkyPaletteEngine.SKY_VIRTUAL_W
            val sy = h / SkyPaletteEngine.SKY_VIRTUAL_H

            val skyBrush = Brush.verticalGradient(
                0.0f to palette.skyTop,
                0.55f to palette.skyMid,
                1.0f to palette.skyBottom,
            )

            val t = if (palette.isSun) {
                ((palette.hour - 6.0f) / 13.0f).coerceIn(0.06f, 0.94f)
            } else {
                val nightH = if (palette.hour >= 19.0f) palette.hour - 19.0f else palette.hour + 5.0f
                (nightH / 11.0f).coerceIn(0.06f, 0.94f)
            }

            val cx = (48f + t * 316f) * sx
            val cy = (626f - sin(t * PI.toFloat()) * 52f) * sy
            val center = Offset(cx, cy)

            val glowRadius = (if (palette.isSun) 52f else 46f) * sx
            val glowColor = if (palette.isSun) {
                if (palette.hour < 8f || palette.hour > 16.5f) Color(0x73FFD670) else Color(0x6BFFEEA2)
            } else {
                Color(0x47D6E2FF)
            }
            val glowBrush = Brush.radialGradient(
                0.0f to glowColor,
                0.45f to glowColor.copy(alpha = glowColor.alpha * 0.45f),
                1.0f to Color.Transparent,
                center = center,
                radius = glowRadius,
            )
            val discColor = if (palette.hour < 8f || palette.hour > 16.5f) {
                Color(0xFFFFD872)
            } else {
                Color(0xFFFFE896)
            }
            val moonBounds = Rect(cx - 20f * sx, cy - 20f * sx, cx + 20f * sx, cy + 20f * sx)
            val moonCutCenter = Offset(cx + 5.2f * sx, cy - 3.0f * sy)
            val starColor = Color(0xFFEEF3FF)

            onDrawBehind {
                // Clean 3-stop continuous sky gradient (zero texture behind task text)
                drawRect(brush = skyBrush, size = size)

                if (palette.starsAlpha > 0.01f) {
                    for (s in SkyPaletteEngine.STAR_FIELD) {
                        drawCircle(
                            color = starColor.copy(alpha = (s.alpha * palette.starsAlpha).coerceIn(0f, 1f)),
                            radius = s.radius * sx,
                            center = Offset(s.x * sx, s.y * sy),
                        )
                    }
                }

                drawCircle(brush = glowBrush, radius = glowRadius, center = center)

                if (palette.isSun) {
                    drawCircle(color = discColor.copy(alpha = 0.86f), radius = 14.5f * sx, center = center)
                } else {
                    drawIntoCanvas { canvas ->
                        canvas.saveLayer(moonBounds, moonPaint)
                        drawCircle(color = Color(0xE6EDF1FF), radius = 13.5f * sx, center = center)
                        drawCircle(
                            color = Color.Transparent,
                            radius = 12.2f * sx,
                            center = moonCutCenter,
                            blendMode = BlendMode.Clear,
                        )
                        canvas.restore()
                    }
                }
            }
        },
    )
}

@Composable
fun TinyWingsHillsAndCyclistCanvas(
    palette: SkyPalette,
    targetProgress: Float,
    isCelebrating: Boolean,
    onArriveAtFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var displayedProgress by remember { mutableFloatStateOf(targetProgress.coerceIn(0f, 1f)) }
    var hillPhase by remember { mutableFloatStateOf(0.4f) }
    var pedalPhase by remember { mutableFloatStateOf(0f) }
    var wheelAngle by remember { mutableFloatStateOf(0f) }
    var flagWavePhase by remember { mutableFloatStateOf(0f) }
    var celebLift by remember { mutableFloatStateOf(0f) }
    var arrivedCallbackFired by remember { mutableStateOf(false) }

    val hillCache = remember { HillPathCache() }
    val dp = remember { DynamicPaths() }

    LaunchedEffect(targetProgress, isCelebrating) {
        if (isCelebrating) {
            displayedProgress = 1f
            val startNanos = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val elapsed = (now - startNanos) / 1_000_000_000f
                celebLift = (1f - cos(elapsed * 2.55f)) * 0.5f * 1.7f
                flagWavePhase = elapsed * 2.25f
            }
        } else {
            celebLift = 0f
            val target = targetProgress.coerceIn(0f, 1f)
            val startP = displayedProgress
            val delta = target - startP
            if (delta > 0.002f) {
                arrivedCallbackFired = false
                val durationSec = ((1320f + abs(delta) * 860f).coerceIn(1450f, 2150f)) / 1000f
                val startNanos = withFrameNanos { it }
                var prevP = startP
                while (true) {
                    val now = withFrameNanos { it }
                    val rawT = (((now - startNanos) / 1_000_000_000f) / durationSec).coerceIn(0f, 1f)
                    val eased = ultraSmoothEase(rawT)
                    val nextP = startP + delta * eased
                    val stepDist = abs(nextP - prevP) * (FINISH_X - START_X)
                    prevP = nextP
                    displayedProgress = nextP
                    wheelAngle += stepDist * 9.5f
                    pedalPhase += stepDist * 0.34f
                    flagWavePhase = (now / 1_000_000_000f) * 2.25f
                    if (rawT >= 1f) break
                }
                displayedProgress = target
                if (target >= 0.999f && !arrivedCallbackFired) {
                    arrivedCallbackFired = true
                    onArriveAtFinish()
                }
            } else if (delta < -0.002f) {
                arrivedCallbackFired = false
                val startPhase = hillPhase
                val phaseShift = max(0.9f, abs(delta) * 4.4f)
                val durationSec = 1.65f
                val startNanos = withFrameNanos { it }
                var prevT = 0f
                while (true) {
                    val now = withFrameNanos { it }
                    val rawT = (((now - startNanos) / 1_000_000_000f) / durationSec).coerceIn(0f, 1f)
                    val eased = ultraSmoothEase(rawT)
                    val dt = max(0f, eased - prevT)
                    prevT = eased
                    displayedProgress = startP + delta * eased
                    hillPhase = startPhase + phaseShift * eased
                    pedalPhase += dt * 7.8f
                    wheelAngle += dt * 215f
                    flagWavePhase = (now / 1_000_000_000f) * 2.25f
                    if (rawT >= 1f) break
                }
                displayedProgress = target
            } else {
                displayedProgress = target
            }
        }
    }

    Canvas(modifier = modifier) {
        val scale = max(size.width / HILL_VIEW_W, size.height / HILL_VIEW_H)
        val offsetX = (size.width - HILL_VIEW_W * scale) / 2f
        val offsetY = size.height - HILL_VIEW_H * scale
        val hillSize = Size(HILL_VIEW_W, HILL_VIEW_H)
        val midTexAlpha = if (palette.isLight) 0.55f else 0.32f
        val fgTexAlpha = if (palette.isLight) 0.72f else 0.38f

        hillCache.ensure(hillPhase)

        withTransform({
            translate(left = offsetX, top = offsetY)
            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
        }) {
            // 1. Far washed-out hill
            drawPath(hillCache.farArea, color = palette.hillFar)

            // 2. Midground hill with light-only matte paper tooth
            clipPath(hillCache.midArea) {
                drawPath(hillCache.midArea, color = palette.hillMidTop)
                drawPath(hillCache.midLower, color = palette.hillMidBottom)
                drawRect(brush = PAPER_SHADER_BRUSH, size = hillSize, alpha = midTexAlpha)
            }

            // 3. Foreground Tiny Wings hill — T3 Layered Cut-Paper (soft dark stripe shadows, zero white edges)
            clipPath(hillCache.fgArea) {
                for (i in 0 until 6) {
                    val color = palette.hillStripes.getOrElse(i) { palette.hillStripes.last() }
                    if (i > 0) {
                        drawPath(
                            path = hillCache.seams[i],
                            color = Color.Black.copy(alpha = 0.085f),
                            style = Stroke(width = 3.4f),
                        )
                    }
                    drawPath(path = hillCache.stripes[i], color = color)
                }
                drawRect(brush = PAPER_SHADER_BRUSH, size = hillSize, alpha = fgTexAlpha)
            }

            // 4. Finish line checkered flag
            val fy = fgHillY(FLAG_X, hillPhase)
            drawFinishFlag(dp, FLAG_X, fy, flagWavePhase)

            // 5. Miniature cyclist
            val rx = progressToX(displayedProgress)
            val ry = fgHillY(rx, hillPhase)
            val slope = fgHillSlope(rx, hillPhase)
            val deg = (atan(slope) * 180f / PI.toFloat()) * if (isCelebrating) 0.35f else 1f

            translate(left = rx, top = ry) {
                rotate(degrees = deg, pivot = Offset.Zero) {
                    if (isCelebrating) {
                        drawCelebratingCyclist(dp, celebLift)
                    } else {
                        drawRidingCyclist(
                            dp = dp,
                            pedalPhase = pedalPhase,
                            wheelAngle = wheelAngle,
                            headlightAlpha = palette.headlightAlpha,
                        )
                    }
                }
            }
        }
    }
}

private fun fillAreaPath(
    path: Path,
    fn: (Float, Float) -> Float,
    phase: Float,
    yOffset: Float,
    wobble: Float,
    step: Float = 10f,
) {
    path.reset()
    path.moveTo(0f, HILL_VIEW_H)
    var x = 0f
    while (x <= HILL_VIEW_W + step) {
        val cx = min(x, HILL_VIEW_W)
        val organic = if (wobble != 0f) sin(cx * 0.032f + phase * 1.1f) * wobble else 0f
        path.lineTo(cx, fn(cx, phase) + yOffset + organic)
        x += step
    }
    path.lineTo(HILL_VIEW_W, HILL_VIEW_H)
    path.close()
}

private fun fillLinePath(
    path: Path,
    fn: (Float, Float) -> Float,
    phase: Float,
    yOffset: Float,
    wobble: Float,
    step: Float = 10f,
) {
    path.reset()
    var x = 0f
    var first = true
    while (x <= HILL_VIEW_W + step) {
        val cx = min(x, HILL_VIEW_W)
        val organic = if (wobble != 0f) sin(cx * 0.032f + phase * 1.1f) * wobble else 0f
        val y = fn(cx, phase) + yOffset + organic
        if (first) {
            path.moveTo(cx, y)
            first = false
        } else {
            path.lineTo(cx, y)
        }
        x += step
    }
}

private fun DrawScope.drawFinishFlag(dp: DynamicPaths, x: Float, y: Float, wavePhase: Float) {
    translate(left = x, top = y) {
        drawLine(Color(0xFF3C3438), Offset(0f, 2f), Offset(0f, -36f), strokeWidth = 2f, cap = StrokeCap.Round)
        drawCircle(color = Color(0xFFF3F4F6), radius = 1.9f, center = Offset(0f, -37f))

        val skew = sin(wavePhase) * 1.1f
        val flagRect = dp.flagRect
        flagRect.reset()
        flagRect.moveTo(0.8f, -36f)
        flagRect.lineTo(18.4f, -36f + skew)
        flagRect.lineTo(18.4f, -25f + skew)
        flagRect.lineTo(0.8f, -25f)
        flagRect.close()
        drawPath(flagRect, color = Color.White)
        clipPath(flagRect) {
            for (row in 0 until 2) {
                for (col in 0 until 4) {
                    if ((row + col) % 2 == 0) {
                        drawRect(
                            color = Color(0xFF232328),
                            topLeft = Offset(0.8f + col * 4.4f, -36f + row * 5.5f + skew * (col / 4f)),
                            size = Size(4.4f, 5.5f),
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawRidingCyclist(
    dp: DynamicPaths,
    pedalPhase: Float,
    wheelAngle: Float,
    headlightAlpha: Float,
) {
    if (headlightAlpha > 0.02f) {
        val cone = dp.cone
        cone.reset()
        cone.moveTo(8.5f, -13.5f)
        cone.lineTo(36f, -22f)
        cone.lineTo(36f, -5f)
        cone.close()
        drawPath(
            path = cone,
            brush = Brush.horizontalGradient(
                0f to Color(0xFFFFF4C4).copy(alpha = 0.45f * headlightAlpha),
                1f to Color.Transparent,
                startX = 8.5f,
                endX = 36f,
            ),
        )
    }

    drawOval(Color(0x33000000), topLeft = Offset(-10.4f, -1.3f), size = Size(22f, 3.4f))

    val hipX = -0.8f
    val hipY = -14.8f
    val crankX = 0.8f
    val crankY = -5.8f
    val crankR = 2.7f

    fun drawLeg(angle: Float, shortsColor: Color, shortsWidth: Float, calfColor: Color, calfWidth: Float, shoeColor: Color, shoeR: Float) {
        val px = crankX + cos(angle) * crankR
        val py = crankY + sin(angle) * crankR
        val kx = (px + hipX) * 0.5f + 3.0f
        val ky = (hipY + py) * 0.5f - 1.2f
        drawLine(shortsColor, Offset(hipX, hipY), Offset(kx, ky), strokeWidth = shortsWidth, cap = StrokeCap.Round)
        drawLine(calfColor, Offset(kx, ky), Offset(px, py), strokeWidth = calfWidth, cap = StrokeCap.Round)
        drawCircle(shoeColor, radius = shoeR, center = Offset(px + 0.6f, py + 0.3f))
    }

    drawLeg(pedalPhase + PI.toFloat(), Color(0xFF2C3038), 2.3f, Color(0xFFCCA584), 1.95f, Color(0xFF26262C), 1.25f)

    fun drawWheel(cx: Float) {
        rotate(degrees = wheelAngle, pivot = Offset(cx, -5.5f)) {
            drawCircle(Color(0xFF464D5C), radius = 5.1f, center = Offset(cx, -5.5f), style = Stroke(1.6f))
            drawCircle(Color(0xFFEF4D43), radius = 4.1f, center = Offset(cx, -5.5f), style = Stroke(0.9f))
            for (ang in floatArrayOf(0f, 60f, 120f)) {
                val rad = ang * PI.toFloat() / 180f
                val dx = cos(rad) * 3.8f
                val dy = sin(rad) * 3.8f
                drawLine(Color(0x66828C9E), Offset(cx - dx, -5.5f - dy), Offset(cx + dx, -5.5f + dy), strokeWidth = 0.6f)
            }
        }
    }
    drawWheel(-7.2f)
    drawWheel(8.4f)

    val frame = dp.frame
    frame.reset()
    frame.moveTo(-7.2f, -5.5f)
    frame.lineTo(0.8f, -5.8f)
    frame.lineTo(6.2f, -12.6f)
    frame.lineTo(-2.6f, -12.6f)
    frame.close()
    frame.moveTo(0.8f, -5.8f)
    frame.lineTo(-3.1f, -14.2f)
    frame.moveTo(6.2f, -12.6f)
    frame.lineTo(8.4f, -5.5f)
    frame.moveTo(5.8f, -13.6f)
    frame.lineTo(7.8f, -13.8f)
    frame.cubicTo(9.2f, -13.8f, 9.2f, -11.4f, 7.8f, -11.4f)
    drawPath(frame, color = Color(0xFFEF443B), style = Stroke(width = 1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawLine(Color(0xFF2C313B), Offset(-5.2f, -14.4f), Offset(-1.2f, -14.4f), strokeWidth = 1.7f, cap = StrokeCap.Round)

    val shortsHip = dp.shorts
    shortsHip.reset()
    shortsHip.moveTo(-3.1f, -14.5f)
    shortsHip.quadraticTo(0f, -13.2f, 2.2f, -14.5f)
    shortsHip.lineTo(1.2f, -17.6f)
    shortsHip.lineTo(-2.5f, -17.3f)
    shortsHip.close()
    drawPath(shortsHip, color = Color(0xFF333740))
    drawPath(shortsHip, color = Color(0xFF1E2026), style = Stroke(0.65f))

    val jersey = dp.jersey
    jersey.reset()
    jersey.moveTo(-3.0f, -16.8f)
    jersey.quadraticTo(0.4f, -22.2f, 4.8f, -20.8f)
    jersey.lineTo(5.6f, -18.0f)
    jersey.quadraticTo(1.8f, -15.8f, -1.6f, -15.8f)
    jersey.close()
    drawPath(jersey, color = Color(0xFFF7D23C))
    drawPath(jersey, color = Color(0xFF2A2426), style = Stroke(0.9f, join = StrokeJoin.Round))

    drawLeg(pedalPhase, Color(0xFF333740), 2.45f, Color(0xFFE8C19E), 2.0f, Color(0xFF2C313B), 1.3f)

    val arm = dp.arm
    arm.reset()
    arm.moveTo(2.8f, -19.2f)
    arm.lineTo(5.8f, -16.2f)
    arm.lineTo(7.4f, -13.8f)
    drawPath(arm, color = Color(0xFFE8C19E), style = Stroke(2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(Color(0xFFD93D35), radius = 1.35f, center = Offset(7.6f, -13.6f))

    drawCircle(Color(0xFFE8C19E), radius = 3.2f, center = Offset(4.6f, -23.4f))
    drawCircle(Color(0xFF2A2426), radius = 3.2f, center = Offset(4.6f, -23.4f), style = Stroke(0.85f))
    drawCircle(Color(0xFF232329), radius = 0.45f, center = Offset(6.1f, -23.6f))

    val helmet = dp.helmet
    helmet.reset()
    helmet.moveTo(0.9f, -24.4f)
    helmet.cubicTo(1.2f, -28.0f, 7.6f, -28.2f, 8.2f, -24.4f)
    helmet.lineTo(6.4f, -24.0f)
    helmet.lineTo(1.6f, -24.0f)
    helmet.close()
    drawPath(helmet, color = Color(0xFFF1F3F6))
    drawPath(helmet, color = Color(0xFF2A2426), style = Stroke(0.85f, join = StrokeJoin.Round))
    drawLine(Color(0xFF6C7380), Offset(3.2f, -26.2f), Offset(4.4f, -25.1f), strokeWidth = 0.8f, cap = StrokeCap.Round)
    drawLine(Color(0xFF6C7380), Offset(5.2f, -26.3f), Offset(6.2f, -25.2f), strokeWidth = 0.8f, cap = StrokeCap.Round)
}

private fun DrawScope.drawCelebratingCyclist(dp: DynamicPaths, lift: Float) {
    drawOval(Color(0x38000000), topLeft = Offset(-7.6f, -1.1f), size = Size(15.2f, 3.0f))

    drawLine(Color(0xFF26282F), Offset(-2.1f, -9.5f), Offset(-2.6f, -1.2f), strokeWidth = 2.9f, cap = StrokeCap.Round)
    drawLine(Color(0xFFECC7A4), Offset(-2.1f, -9.5f), Offset(-2.6f, -1.2f), strokeWidth = 1.85f, cap = StrokeCap.Round)
    drawLine(Color(0xFF26282F), Offset(2.1f, -9.5f), Offset(2.6f, -1.2f), strokeWidth = 2.9f, cap = StrokeCap.Round)
    drawLine(Color(0xFFECC7A4), Offset(2.1f, -9.5f), Offset(2.6f, -1.2f), strokeWidth = 1.85f, cap = StrokeCap.Round)

    drawCircle(Color(0xFF323742), radius = 1.4f, center = Offset(-2.9f, -0.8f))
    drawCircle(Color(0xFF181A20), radius = 1.4f, center = Offset(-2.9f, -0.8f), style = Stroke(0.6f))
    drawCircle(Color(0xFF323742), radius = 1.4f, center = Offset(2.9f, -0.8f))
    drawCircle(Color(0xFF181A20), radius = 1.4f, center = Offset(2.9f, -0.8f), style = Stroke(0.6f))

    val shorts = dp.shorts
    shorts.reset()
    shorts.moveTo(-3.5f, -12.6f)
    shorts.lineTo(3.5f, -12.6f)
    shorts.lineTo(3.4f, -9.8f)
    shorts.lineTo(3.2f, -7.4f)
    shorts.lineTo(1.2f, -7.4f)
    shorts.lineTo(0f, -9.9f)
    shorts.lineTo(-1.2f, -7.4f)
    shorts.lineTo(-3.2f, -7.4f)
    shorts.lineTo(-3.4f, -9.8f)
    shorts.close()
    drawPath(shorts, color = Color(0xFF363B46))
    drawPath(shorts, color = Color(0xFF1E2026), style = Stroke(0.65f, join = StrokeJoin.Round))

    drawCircle(Color(0xFFECC7A4), radius = 3.05f, center = Offset(0f, -21.4f))
    drawCircle(Color(0xFF2A2426), radius = 3.05f, center = Offset(0f, -21.4f), style = Stroke(0.78f))
    drawCircle(Color(0xFF232329), radius = 0.4f, center = Offset(-1.0f, -21.7f))
    drawCircle(Color(0xFF232329), radius = 0.4f, center = Offset(1.0f, -21.7f))

    val smile = dp.smile
    smile.reset()
    smile.moveTo(-1.1f, -20.2f)
    smile.quadraticTo(0f, -19.2f, 1.1f, -20.2f)
    drawPath(smile, color = Color(0xFF232329), style = Stroke(0.55f, cap = StrokeCap.Round))

    val helmet = dp.helmet
    helmet.reset()
    helmet.moveTo(-3.25f, -22.2f)
    helmet.cubicTo(-2.85f, -25.7f, 2.85f, -25.7f, 3.25f, -22.2f)
    helmet.close()
    drawPath(helmet, color = Color(0xFFF5F7FA))
    drawPath(helmet, color = Color(0xFF2A2426), style = Stroke(0.78f))

    val l1 = 5.8f
    val l2 = 5.8f
    val sx = 3.3f
    val sy = -17.0f
    val hx = 5.9f
    val hy = -25.6f - lift
    val dx = hx - sx
    val dy = hy - sy
    val d = hypot(dx, dy).coerceIn(abs(l1 - l2) + 0.01f, l1 + l2 - 0.01f)
    val a = (l1 * l1 - l2 * l2 + d * d) / (2f * d)
    val h = sqrt((l1 * l1 - a * a).coerceAtLeast(0f))
    val ux = dx / d
    val uy = dy / d
    val ex = sx + ux * a + -uy * h
    val ey = sy + uy * a + ux * h

    val leftArm = dp.leftArm
    leftArm.reset()
    leftArm.moveTo(-sx, sy); leftArm.lineTo(-ex, ey); leftArm.lineTo(-hx, hy)
    val rightArm = dp.rightArm
    rightArm.reset()
    rightArm.moveTo(sx, sy); rightArm.lineTo(ex, ey); rightArm.lineTo(hx, hy)

    drawPath(leftArm, Color(0xFF2A2426), style = Stroke(3.0f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(leftArm, Color(0xFFECC7A4), style = Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(rightArm, Color(0xFF2A2426), style = Stroke(3.0f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(rightArm, Color(0xFFECC7A4), style = Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))

    drawCircle(Color(0xFFE0433A), radius = 1.45f, center = Offset(-hx, hy))
    drawCircle(Color(0xFF2A2426), radius = 1.45f, center = Offset(-hx, hy), style = Stroke(0.6f))
    drawCircle(Color(0xFFE0433A), radius = 1.45f, center = Offset(hx, hy))
    drawCircle(Color(0xFF2A2426), radius = 1.45f, center = Offset(hx, hy), style = Stroke(0.6f))

    translate(left = 0f, top = -29.4f - lift) {
        drawCircle(Color(0xFF363C48), radius = 4.2f, center = Offset(-7.2f, 2f), style = Stroke(1.5f))
        drawCircle(Color(0xFFEF4D43), radius = 3.2f, center = Offset(-7.2f, 2f), style = Stroke(0.8f))
        drawCircle(Color(0xFF363C48), radius = 4.2f, center = Offset(7.2f, 2f), style = Stroke(1.5f))
        drawCircle(Color(0xFFEF4D43), radius = 3.2f, center = Offset(7.2f, 2f), style = Stroke(0.8f))
        val bike = dp.frame
        bike.reset()
        bike.moveTo(-7.2f, 2f); bike.lineTo(-1f, 2f); bike.lineTo(4.6f, -3.8f); bike.lineTo(-3.1f, -3.8f); bike.close()
        bike.moveTo(-1f, 2f); bike.lineTo(-3.6f, -5.2f)
        bike.moveTo(4.6f, -3.8f); bike.lineTo(7.2f, 2f)
        bike.moveTo(4.2f, -5.0f); bike.lineTo(6.3f, -5.0f)
        drawPath(bike, Color(0xFFEF443B), style = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(Color(0xFF2C313B), Offset(-5.0f, -5.3f), Offset(-2.0f, -5.3f), strokeWidth = 1.4f, cap = StrokeCap.Round)
    }

    val jersey = dp.jersey
    jersey.reset()
    jersey.moveTo(-4.2f, -18.3f)
    jersey.quadraticTo(0f, -19.3f, 4.2f, -18.3f)
    jersey.lineTo(4.0f, -11.9f)
    jersey.lineTo(-4.0f, -11.9f)
    jersey.close()
    drawPath(jersey, color = Color(0xFFF7D23C))
    drawPath(jersey, color = Color(0xFF2A2426), style = Stroke(0.82f, join = StrokeJoin.Round))
}
