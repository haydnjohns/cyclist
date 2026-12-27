package com.todoapp.voice.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import java.util.Calendar

data class StarPoint(
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
)

@Immutable
data class SkyPalette(
    val hour: Float,
    val isLight: Boolean,
    val isSun: Boolean,
    val skyTop: Color,
    val skyMid: Color,
    val skyBottom: Color,
    val hillFar: Color,
    val hillMidTop: Color,
    val hillMidBottom: Color,
    val hillStripes: List<Color>,
    val starsAlpha: Float,
    val headlightAlpha: Float,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val surfaceElevated: Color,
    val outline: Color,
    val primary: Color,
    val primarySoft: Color,
    val snackbarBg: Color,
    val snackbarFg: Color,
    val snackbarAction: Color,
    val checkDoneBg: Color,
    val checkDoneFg: Color,
)

private data class PaletteKeyframe(
    val h: Float,
    val skyTop: Color,
    val skyMid: Color,
    val skyBottom: Color,
    val hillFar: Color,
    val hillMidTop: Color,
    val hillMidBottom: Color,
    val hillStripes: List<Color>,
    val stars: Float,
    val headlight: Float,
)

object SkyPaletteEngine {
    const val SKY_VIRTUAL_W = 412f
    const val SKY_VIRTUAL_H = 800f

    private val KEYFRAMES = listOf(
        PaletteKeyframe(
            h = 0.0f,
            skyTop = Color(0xFF0D1220),
            skyMid = Color(0xFF141C31),
            skyBottom = Color(0xFF1D2740),
            hillFar = Color(0xFF1A2338),
            hillMidTop = Color(0xFF162136),
            hillMidBottom = Color(0xFF141E31),
            hillStripes = listOf(
                Color(0xFF273752), Color(0xFF31425E), Color(0xFF1F2D45),
                Color(0xFF364761), Color(0xFF1B283F), Color(0xFF25344D),
            ),
            stars = 1.0f,
            headlight = 0.95f,
        ),
        PaletteKeyframe(
            h = 4.8f,
            skyTop = Color(0xFF12182D),
            skyMid = Color(0xFF1D2440),
            skyBottom = Color(0xFF2D3154),
            hillFar = Color(0xFF272948),
            hillMidTop = Color(0xFF242744),
            hillMidBottom = Color(0xFF1F233C),
            hillStripes = listOf(
                Color(0xFF353257), Color(0xFF42395F), Color(0xFF2A2A4D),
                Color(0xFF493E62), Color(0xFF232544), Color(0xFF312F50),
            ),
            stars = 0.92f,
            headlight = 0.85f,
        ),
        PaletteKeyframe(
            h = 6.2f,
            skyTop = Color(0xFFE7B5B1),
            skyMid = Color(0xFFF2CDC1),
            skyBottom = Color(0xFFFAE4D5),
            hillFar = Color(0xFFECCDC7),
            hillMidTop = Color(0xFFE1B2AE),
            hillMidBottom = Color(0xFFD6A0A2),
            hillStripes = listOf(
                Color(0xFFE6887C), Color(0xFFF0A78A), Color(0xFFD77983),
                Color(0xFFB8819C), Color(0xFF9D6F93), Color(0xFFC87E88),
            ),
            stars = 0.08f,
            headlight = 0.05f,
        ),
        PaletteKeyframe(
            h = 8.5f,
            skyTop = Color(0xFFC4E0F4),
            skyMid = Color(0xFFD8EBF8),
            skyBottom = Color(0xFFEDF6FC),
            hillFar = Color(0xFFD2E7EA),
            hillMidTop = Color(0xFFB4DADE),
            hillMidBottom = Color(0xFF9FCAD0),
            hillStripes = listOf(
                Color(0xFF82C295), Color(0xFFA3D39B), Color(0xFF69B187),
                Color(0xFFD8C496), Color(0xFF5C9D7D), Color(0xFF93CA98),
            ),
            stars = 0.0f,
            headlight = 0.0f,
        ),
        PaletteKeyframe(
            h = 13.0f,
            skyTop = Color(0xFFBCDAF2),
            skyMid = Color(0xFFD4E8F7),
            skyBottom = Color(0xFFEAF4FC),
            hillFar = Color(0xFFCDE4E8),
            hillMidTop = Color(0xFFAED5DA),
            hillMidBottom = Color(0xFF99C4CC),
            hillStripes = listOf(
                Color(0xFF7EBF91), Color(0xFF9ED198), Color(0xFF64AE84),
                Color(0xFFD5C192), Color(0xFF589979), Color(0xFF8DC794),
            ),
            stars = 0.0f,
            headlight = 0.0f,
        ),
        PaletteKeyframe(
            h = 16.5f,
            skyTop = Color(0xFFE3C0AA),
            skyMid = Color(0xFFEDD0B6),
            skyBottom = Color(0xFFF7E5CC),
            hillFar = Color(0xFFE8CEB8),
            hillMidTop = Color(0xFFD9B2A2),
            hillMidBottom = Color(0xFFCCA09A),
            hillStripes = listOf(
                Color(0xFFE08B78), Color(0xFFEBA880), Color(0xFFCF7D7F),
                Color(0xFFB47C90), Color(0xFF966B85), Color(0xFFC88C7F),
            ),
            stars = 0.0f,
            headlight = 0.0f,
        ),
        PaletteKeyframe(
            h = 18.0f,
            skyTop = Color(0xFFE7A48A),
            skyMid = Color(0xFFF1C09E),
            skyBottom = Color(0xFFF8DFC0),
            hillFar = Color(0xFFECC6B2),
            hillMidTop = Color(0xFFDEA69A),
            hillMidBottom = Color(0xFFD09193),
            hillStripes = listOf(
                Color(0xFFE57C6F), Color(0xFFF09F74), Color(0xFFD86D78),
                Color(0xFFB76C8B), Color(0xFF935C82), Color(0xFFC86F7C),
            ),
            stars = 0.04f,
            headlight = 0.0f,
        ),
        PaletteKeyframe(
            h = 19.3f,
            skyTop = Color(0xFF1C223C),
            skyMid = Color(0xFF2A2E50),
            skyBottom = Color(0xFF433C62),
            hillFar = Color(0xFF39375A),
            hillMidTop = Color(0xFF313254),
            hillMidBottom = Color(0xFF2B2D4D),
            hillStripes = listOf(
                Color(0xFF4D446E), Color(0xFF5D4A72), Color(0xFF3F3D66),
                Color(0xFF694E6F), Color(0xFF313457), Color(0xFF453E68),
            ),
            stars = 0.65f,
            headlight = 0.8f,
        ),
        PaletteKeyframe(
            h = 21.0f,
            skyTop = Color(0xFF0F1526),
            skyMid = Color(0xFF172038),
            skyBottom = Color(0xFF222D48),
            hillFar = Color(0xFF1B243B),
            hillMidTop = Color(0xFF182238),
            hillMidBottom = Color(0xFF151F33),
            hillStripes = listOf(
                Color(0xFF283854), Color(0xFF334562), Color(0xFF202E47),
                Color(0xFF384964), Color(0xFF1B283F), Color(0xFF25354E),
            ),
            stars = 0.96f,
            headlight = 0.95f,
        ),
        PaletteKeyframe(
            h = 24.0f,
            skyTop = Color(0xFF0D1220),
            skyMid = Color(0xFF141C31),
            skyBottom = Color(0xFF1D2740),
            hillFar = Color(0xFF1A2338),
            hillMidTop = Color(0xFF162136),
            hillMidBottom = Color(0xFF141E31),
            hillStripes = listOf(
                Color(0xFF273752), Color(0xFF31425E), Color(0xFF1F2D45),
                Color(0xFF364761), Color(0xFF1B283F), Color(0xFF25344D),
            ),
            stars = 1.0f,
            headlight = 0.95f,
        ),
    )

    // Deterministic 48-star low-horizon field (same LCG seed 2026 as approved prototype)
    val STAR_FIELD: List<StarPoint> = run {
        var seed = 2026L
        fun nextRand(): Float {
            seed = (seed * 16807L) % 2147483647L
            return (seed - 1L).toFloat() / 2147483646f
        }
        data class Band(
            val yMin: Float, val yMax: Float, val count: Int,
            val opMin: Float, val opMax: Float, val rMin: Float, val rMax: Float,
        )
        val bands = listOf(
            Band(625f, 705f, 18, 0.34f, 0.66f, 0.72f, 1.25f),
            Band(560f, 625f, 15, 0.22f, 0.44f, 0.62f, 1.08f),
            Band(495f, 560f, 10, 0.10f, 0.24f, 0.55f, 0.86f),
            Band(430f, 495f, 5, 0.03f, 0.10f, 0.50f, 0.72f),
        )
        buildList {
            for (b in bands) {
                repeat(b.count) {
                    val y = b.yMin + nextRand() * (b.yMax - b.yMin)
                    val x = 14f + nextRand() * (SKY_VIRTUAL_W - 28f)
                    val r = b.rMin + nextRand() * (b.rMax - b.rMin)
                    val fade = ((y - 420f) / 250f).coerceIn(0f, 1f)
                    val alpha = (b.opMin + nextRand() * (b.opMax - b.opMin)) * (0.25f + fade * 0.75f)
                    add(StarPoint(x = x, y = y, radius = r, alpha = alpha))
                }
            }
        }
    }

    fun currentLocalHour(): Float {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f
    }

    fun perceivedLuminance(c: Color): Float =
        0.299f * c.red + 0.587f * c.green + 0.114f * c.blue

    fun samplePaletteAtHour(rawHour: Float): SkyPalette {
        val h = ((rawHour % 24f) + 24f) % 24f
        var a = KEYFRAMES.first()
        var b = KEYFRAMES.last()
        for (i in 0 until KEYFRAMES.lastIndex) {
            if (h >= KEYFRAMES[i].h && h <= KEYFRAMES[i + 1].h) {
                a = KEYFRAMES[i]
                b = KEYFRAMES[i + 1]
                break
            }
        }
        val span = (b.h - a.h).coerceAtLeast(0.0001f)
        val t = ((h - a.h) / span).coerceIn(0f, 1f)

        val skyTop = lerp(a.skyTop, b.skyTop, t)
        val skyMid = lerp(a.skyMid, b.skyMid, t)
        val skyBottom = lerp(a.skyBottom, b.skyBottom, t)
        val isLight = perceivedLuminance(skyMid) >= 0.52f
        val isSun = h >= 6.0f && h < 19.0f

        return if (isLight) {
            SkyPalette(
                hour = h,
                isLight = true,
                isSun = isSun,
                skyTop = skyTop,
                skyMid = skyMid,
                skyBottom = skyBottom,
                hillFar = lerp(a.hillFar, b.hillFar, t),
                hillMidTop = lerp(a.hillMidTop, b.hillMidTop, t),
                hillMidBottom = lerp(a.hillMidBottom, b.hillMidBottom, t),
                hillStripes = a.hillStripes.indices.map { lerp(a.hillStripes[it], b.hillStripes[it], t) },
                starsAlpha = a.stars + (b.stars - a.stars) * t,
                headlightAlpha = a.headlight + (b.headlight - a.headlight) * t,
                textPrimary = Color(0xFF1E2026),
                textSecondary = Color(0xB81E2026),
                textMuted = Color(0x7A1E2026),
                divider = Color(0x1F1E2026),
                surfaceElevated = Color(0xF5FCF8F5),
                outline = Color(0x291E2026),
                primary = Color(0xFF1A73E8),
                primarySoft = Color(0x241A73E8),
                snackbarBg = Color(0xFF24262E),
                snackbarFg = Color(0xFFF6F5F4),
                snackbarAction = Color(0xFF9AC2FF),
                checkDoneBg = Color(0x7A1E2026),
                checkDoneFg = skyMid,
            )
        } else {
            SkyPalette(
                hour = h,
                isLight = false,
                isSun = isSun,
                skyTop = skyTop,
                skyMid = skyMid,
                skyBottom = skyBottom,
                hillFar = lerp(a.hillFar, b.hillFar, t),
                hillMidTop = lerp(a.hillMidTop, b.hillMidTop, t),
                hillMidBottom = lerp(a.hillMidBottom, b.hillMidBottom, t),
                hillStripes = a.hillStripes.indices.map { lerp(a.hillStripes[it], b.hillStripes[it], t) },
                starsAlpha = a.stars + (b.stars - a.stars) * t,
                headlightAlpha = a.headlight + (b.headlight - a.headlight) * t,
                textPrimary = Color(0xFFEEF1F8),
                textSecondary = Color(0xADEEF1F8),
                textMuted = Color(0x75EEF1F8),
                divider = Color(0x1CEEF1F8),
                surfaceElevated = Color(0xF51C2234),
                outline = Color(0x29EEF1F8),
                primary = Color(0xFF7AB0FF),
                primarySoft = Color(0x2E7AB0FF),
                snackbarBg = Color(0xFF252D44),
                snackbarFg = Color(0xFFF0F4FC),
                snackbarAction = Color(0xFFA8C7FA),
                checkDoneBg = Color(0x70EEF1F8),
                checkDoneFg = skyTop,
            )
        }
    }
}
