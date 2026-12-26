package com.example.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.data.model.LivePowerState
import com.example.data.model.ScheduleStatus
import com.example.data.model.SlotType
import com.example.data.model.TimeSlot
import com.example.domain.ScheduleCalculator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders a classic 12-hour analog clock dial (12 at top, 3 right, 6 bottom, 9 left)
 * with two concentric rings so all 24 hours of the day are visible at once:
 *  - Inner ring: 00:00–12:00 (night / morning)
 *  - Outer ring: 12:00–24:00 (day / evening)
 */
object WidgetClockBitmapRenderer {

    /**
     * Maps any minute of the day (0..1439) to its classic 12-hour analog clock angle in degrees,
     * where -90° is 12 o'clock (top), 0° is 3 o'clock (right), 90° is 6 o'clock (bottom),
     * and 180° is 9 o'clock (left).
     */
    internal fun minuteToClassicClockAngleDeg(minuteOfDay: Int): Double {
        val minIn12h = ((minuteOfDay % 720) + 720) % 720
        return -90.0 + (minIn12h / 720.0) * 360.0
    }

    internal fun angularDiffDeg(a: Double, b: Double): Double {
        val diff = abs((a - b) % 360.0)
        return min(diff, 360.0 - diff)
    }

    fun render(
        slots: List<TimeSlot>,
        liveState: LivePowerState?,
        currentMinuteOfDay: Int,
        isDark: Boolean,
        sizePx: Int = 640,
        showCurrentTimeHand: Boolean = true,
        centerTitleOverride: String? = null,
        centerSubtitleOverride: String? = null
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val normalized = ScheduleCalculator.normalizeSlots(slots)
        val halfHours = ScheduleCalculator.toHalfHourArray(normalized)
        val clampedMinute = currentMinuteOfDay.coerceIn(0, 1439)
        val isAfternoon = clampedMinute >= 720

        val cx = sizePx / 2f
        val cy = sizePx / 2f

        // Dual concentric rings geometry (outer = 12:00–24:00, inner = 00:00–12:00)
        // When live (today), active half-day ring is thicker & vibrant; inactive half-day ring is slimmer & muted.
        // When static (tomorrow), both rings are evenly balanced and fully vivid so the entire 24h day is clear.
        val outerEdge = sizePx * 0.386f
        val ringGap = sizePx * 0.015f
        val activeStroke = sizePx * 0.060f
        val inactiveStroke = sizePx * 0.036f
        val balancedStroke = sizePx * 0.048f

        val outerStroke = if (!showCurrentTimeHand) balancedStroke else if (isAfternoon) activeStroke else inactiveStroke
        val innerStroke = if (!showCurrentTimeHand) balancedStroke else if (!isAfternoon) activeStroke else inactiveStroke

        val outerRadius = outerEdge - outerStroke / 2f
        val outerInnerEdge = outerEdge - outerStroke

        val innerOuterEdge = outerInnerEdge - ringGap
        val innerRadius = innerOuterEdge - innerStroke / 2f
        val innerInnerEdge = innerOuterEdge - innerStroke

        val outerRect = RectF(cx - outerRadius, cy - outerRadius, cx + outerRadius, cy + outerRadius)
        val innerRect = RectF(cx - innerRadius, cy - innerRadius, cx + innerRadius, cy + innerRadius)

        val onColor = if (isDark) Color.parseColor("#10B981") else Color.parseColor("#059669")
        val offColor = if (isDark) Color.parseColor("#EF4444") else Color.parseColor("#DC2626")
        val possibleColor = if (isDark) Color.parseColor("#F59E0B") else Color.parseColor("#D97706")
        val innerDiskColor = if (isDark) Color.parseColor("#FF0F172A") else Color.parseColor("#FFFFFFFF")
        val dividerColor = if (isDark) Color.parseColor("#D90B0F17") else Color.parseColor("#D9F8FAFC")
        val numeralColor = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
        val numeralMajorColor = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
        val handColor = if (isDark) Color.parseColor("#FFFFB703") else Color.parseColor("#D97706")
        val mutedAlpha = if (isDark) 74 else 66

        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.BUTT
        }

        // 1. Draw Inner Ring: 00:00–12:00 (24 half-hour slots, 15° each, 00:00 at 12 o'clock / -90°)
        val sweepPerHalfHour = 360f / 24f // 15° per 30 minutes (30° per hour — classic clock)
        arcPaint.strokeWidth = innerStroke
        val innerAlpha = if (!showCurrentTimeHand || !isAfternoon) 255 else mutedAlpha
        for (i in 0 until 24) {
            arcPaint.color = slotColor(halfHours[i], onColor, offColor, possibleColor)
            arcPaint.alpha = innerAlpha
            val startAngle = -90f + i * sweepPerHalfHour
            canvas.drawArc(innerRect, startAngle, sweepPerHalfHour + 0.4f, false, arcPaint)
        }

        // 2. Draw Outer Ring: 12:00–24:00 (24 half-hour slots, 15° each, 12:00 at 12 o'clock / -90°)
        arcPaint.strokeWidth = outerStroke
        val outerAlpha = if (!showCurrentTimeHand || isAfternoon) 255 else mutedAlpha
        for (i in 0 until 24) {
            arcPaint.color = slotColor(halfHours[24 + i], onColor, offColor, possibleColor)
            arcPaint.alpha = outerAlpha
            val startAngle = -90f + i * sweepPerHalfHour
            canvas.drawArc(outerRect, startAngle, sweepPerHalfHour + 0.4f, false, arcPaint)
        }

        // 3. Crisp 1-hour radial dividers (every 30°) & :30 half-hour notches (every 15° odd) on both rings
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = dividerColor
        }
        for (step in 0 until 24) {
            val angleRad = Math.toRadians(-90.0 + step * 15.0)
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()
            if (step % 2 == 0) {
                val hour = step / 2
                tickPaint.strokeWidth = if (hour % 3 == 0) 4.0f else 2.0f
                tickPaint.alpha = if (!showCurrentTimeHand || !isAfternoon) 225 else 110
                canvas.drawLine(
                    cx + innerInnerEdge * cosA,
                    cy + innerInnerEdge * sinA,
                    cx + innerOuterEdge * cosA,
                    cy + innerOuterEdge * sinA,
                    tickPaint
                )
                tickPaint.alpha = if (!showCurrentTimeHand || isAfternoon) 225 else 110
                canvas.drawLine(
                    cx + outerInnerEdge * cosA,
                    cy + outerInnerEdge * sinA,
                    cx + outerEdge * cosA,
                    cy + outerEdge * sinA,
                    tickPaint
                )
            } else {
                // Half-hour (:30) notch on outer rim of each ring
                tickPaint.strokeWidth = 1.6f
                tickPaint.alpha = if (!showCurrentTimeHand || !isAfternoon) 210 else 95
                canvas.drawLine(
                    cx + (innerOuterEdge - 8f) * cosA,
                    cy + (innerOuterEdge - 8f) * sinA,
                    cx + innerOuterEdge * cosA,
                    cy + innerOuterEdge * sinA,
                    tickPaint
                )
                tickPaint.alpha = if (!showCurrentTimeHand || isAfternoon) 210 else 95
                canvas.drawLine(
                    cx + (outerEdge - 9f) * cosA,
                    cy + (outerEdge - 9f) * sinA,
                    cx + outerEdge * cosA,
                    cy + outerEdge * sinA,
                    tickPaint
                )
            }
        }

        // 3b. Luminous outline framing the active 12-hour ring (today mode only)
        if (showCurrentTimeHand) {
            val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = handColor
                alpha = if (isDark) 190 else 210
                strokeWidth = 2.6f
            }
            val activeOuterBorderR = if (isAfternoon) outerEdge + 1.5f else innerOuterEdge + 1.5f
            val activeInnerBorderR = if (isAfternoon) outerInnerEdge - 1.5f else innerInnerEdge - 1.5f
            canvas.drawCircle(cx, cy, activeOuterBorderR, highlightPaint)
            highlightPaint.alpha = if (isDark) 125 else 145
            highlightPaint.strokeWidth = 1.8f
            canvas.drawCircle(cx, cy, activeInnerBorderR, highlightPaint)
        }

        // 4. Inner clock face disk
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = innerDiskColor
        }
        canvas.drawCircle(cx, cy, innerInnerEdge - 2.5f, fillPaint)

        // 5. Classic 12-hour analog clock numerals: 12 (top), 1, 2, 3 (right), ..., 6 (bottom), ..., 9 (left), 10, 11
        val numeralPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val numeralRadius = innerInnerEdge - 24f
        for (hour in 1..12) {
            val clockStep = if (hour == 12) 0 else hour
            val angleRad = Math.toRadians(-90.0 + clockStep * 30.0)
            val isCardinal = hour % 3 == 0
            numeralPaint.textSize = if (isCardinal) 25f else 17f
            numeralPaint.color = if (isCardinal) numeralMajorColor else numeralColor
            val fm = numeralPaint.fontMetrics
            val verticalOffset = -(fm.ascent + fm.descent) / 2f
            val tx = cx + numeralRadius * cos(angleRad).toFloat()
            val ty = cy + numeralRadius * sin(angleRad).toFloat() + verticalOffset
            canvas.drawText(hour.toString(), tx, ty, numeralPaint)
        }

        // 6. Corner dual-ring legend badges (top-left: inner 00–12, top-right: outer 12–24)
        drawRingLegendBadges(
            canvas = canvas,
            sizePx = sizePx,
            isAfternoon = isAfternoon,
            highlightActiveHalf = showCurrentTimeHand,
            activeColor = handColor,
            mutedColor = numeralColor,
            isDark = isDark
        )

        // 7. Outer rim exact transition timestamps (e.g., "10:30", "11:00", "17:30", "18:00") aligned to classic clock angles
        val transitions = mutableListOf<Pair<Int, SlotType>>() // (minute, targetSlotType)
        for (i in 1 until normalized.size) {
            val prev = normalized[i - 1]
            val curr = normalized[i]
            if (prev.type == curr.type || curr.startMinute !in 1..1439) continue
            transitions.add(curr.startMinute to curr.type)
        }
        // Prioritize transitions in the currently active 12-hour half (when live), then definite outages & power restoration
        val prioritizedTransitions = transitions.sortedWith(
            compareByDescending<Pair<Int, SlotType>> { (minOfDay, _) ->
                if (!showCurrentTimeHand || (minOfDay >= 720) == isAfternoon) 1 else 0
            }.thenByDescending { (_, targetType) ->
                when (targetType) {
                    SlotType.DEFINITE_OUTAGE -> 3
                    SlotType.POWER_ON -> 2
                    SlotType.POSSIBLE_OUTAGE -> 1
                }
            }.thenBy { it.first }
        )

        val placedRects = mutableListOf<RectF>()
        // Reserve corner legend badge zones so rim labels never collide with "00–12" / "12–24" pills
        placedRects.add(RectF(4f, 4f, 122f, 48f))
        placedRects.add(RectF(sizePx - 122f, 4f, sizePx - 4f, 48f))

        val rimLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val rimLabelRadius = outerEdge + 30f

        for ((minute, targetType) in prioritizedTransitions) {
            val angleDeg = minuteToClassicClockAngleDeg(minute)
            val angleRad = Math.toRadians(angleDeg)
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()
            val dotColor = slotColor(targetType, onColor, offColor, possibleColor)
            val isPmTransition = minute >= 720
            val isActiveTransition = !showCurrentTimeHand || (isPmTransition == isAfternoon)

            // Mark the exact ring where this transition occurs
            val dotRadius = if (isPmTransition) outerEdge + 3f else innerRadius
            fillPaint.color = innerDiskColor
            fillPaint.alpha = if (isActiveTransition) 255 else 140
            canvas.drawCircle(cx + dotRadius * cosA, cy + dotRadius * sinA, if (isActiveTransition) 7.5f else 5.5f, fillPaint)
            fillPaint.color = dotColor
            fillPaint.alpha = if (isActiveTransition) 255 else 110
            canvas.drawCircle(cx + dotRadius * cosA, cy + dotRadius * sinA, if (isActiveTransition) 5.2f else 3.8f, fillPaint)
            fillPaint.alpha = 255

            val label = ScheduleCalculator.formatMinute(minute)
            rimLabelPaint.textSize = if (isActiveTransition) 21f else 16.5f
            val rimFm = rimLabelPaint.fontMetrics
            val rimVOffset = -(rimFm.ascent + rimFm.descent) / 2f
            val textW = rimLabelPaint.measureText(label)
            val textH = rimFm.descent - rimFm.ascent
            val lx = (cx + rimLabelRadius * cosA).coerceIn(textW / 2f + 6f, sizePx - textW / 2f - 6f)
            val lyCenter = (cy + rimLabelRadius * sinA).coerceIn(textH / 2f + 4f, sizePx - textH / 2f - 4f)
            val labelRect = RectF(
                lx - textW / 2f - 3f,
                lyCenter - textH / 2f - 2f,
                lx + textW / 2f + 3f,
                lyCenter + textH / 2f + 2f
            )

            // Skip rim text only if its 2D bounding box would collide with an already placed label or corner pill
            if (placedRects.any { RectF.intersects(it, labelRect) }) continue
            placedRects.add(labelRect)

            rimLabelPaint.color = when (targetType) {
                SlotType.DEFINITE_OUTAGE ->
                    if (isDark) Color.parseColor("#FCA5A5") else Color.parseColor("#B91C1C")
                SlotType.POSSIBLE_OUTAGE ->
                    if (isDark) Color.parseColor("#FDE68A") else Color.parseColor("#B45309")
                SlotType.POWER_ON ->
                    if (isDark) Color.parseColor("#6EE7B7") else Color.parseColor("#047857")
            }
            rimLabelPaint.alpha = if (isActiveTransition) 255 else 115
            canvas.drawText(label, lx, lyCenter + rimVOffset, rimLabelPaint)
        }

        // 8. Luminous classic clock hand pointing to exact current time on the active ring (today mode)
        if (showCurrentTimeHand) {
            val nowAngleRad = Math.toRadians(minuteToClassicClockAngleDeg(clampedMinute))
            val cosNow = cos(nowAngleRad).toFloat()
            val sinNow = sin(nowAngleRad).toFloat()
            val handStartR = if (isAfternoon) outerInnerEdge - 6f else innerInnerEdge - 6f
            val handEndR = if (isAfternoon) outerEdge + 8f else innerOuterEdge + 6f

            tickPaint.alpha = 255
            tickPaint.color = if (isDark) Color.WHITE else Color.parseColor("#0F172A")
            tickPaint.strokeWidth = 9.5f
            tickPaint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(
                cx + handStartR * cosNow,
                cy + handStartR * sinNow,
                cx + handEndR * cosNow,
                cy + handEndR * sinNow,
                tickPaint
            )
            tickPaint.color = handColor
            tickPaint.strokeWidth = 5.5f
            canvas.drawLine(
                cx + handStartR * cosNow,
                cy + handStartR * sinNow,
                cx + handEndR * cosNow,
                cy + handEndR * sinNow,
                tickPaint
            )
            fillPaint.color = handColor
            fillPaint.alpha = 255
            canvas.drawCircle(cx + handEndR * cosNow, cy + handEndR * sinNow, 7.5f, fillPaint)
        }

        // 9. Center Telemetry Readout (Tomorrow summary override OR Live Status + Next exact time + Countdown)
        val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }

        if (centerTitleOverride != null) {
            val totalOutageMin = normalized
                .filter { it.type == SlotType.DEFINITE_OUTAGE }
                .sumOf { it.durationMinutes }
            val totalPowerMin = (1440 - totalOutageMin).coerceAtLeast(0)

            centerPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            centerPaint.textSize = 21f
            centerPaint.color = handColor
            canvas.drawText(centerTitleOverride.uppercase(), cx, cy - 36f, centerPaint)

            if (!centerSubtitleOverride.isNullOrBlank()) {
                centerPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                centerPaint.textSize = 28f
                centerPaint.color = numeralMajorColor
                canvas.drawText(centerSubtitleOverride, cx, cy + 4f, centerPaint)
            }

            centerPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            centerPaint.textSize = 19f
            centerPaint.color = if (totalOutageMin > 0) offColor else onColor
            val bottomSummary = if (totalOutageMin > 0) {
                "✕ ${ScheduleCalculator.formatDurationUk(totalOutageMin)}"
            } else {
                "⚡ ${ScheduleCalculator.formatDurationUk(totalPowerMin)}"
            }
            canvas.drawText(bottomSummary, cx, cy + 42f, centerPaint)
        } else if (liveState == null) {
            centerPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            centerPaint.textSize = 26f
            centerPaint.color = numeralMajorColor
            canvas.drawText("Очікування", cx, cy + 8f, centerPaint)
        } else {
            val (statusLabel, statusCol) = when {
                liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS -> "АВАРІЙНІ" to offColor
                liveState.currentSlotType == SlotType.DEFINITE_OUTAGE -> "ВІДКЛЮЧЕННЯ" to offColor
                liveState.currentSlotType == SlotType.POSSIBLE_OUTAGE -> "МОЖЛИВЕ" to possibleColor
                else -> "СВІТЛО Є" to onColor
            }

            // Status caption
            centerPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            centerPaint.textSize = 21f
            centerPaint.color = statusCol
            canvas.drawText(statusLabel, cx, cy - 42f, centerPaint)

            if (liveState.scheduleStatus == ScheduleStatus.EMERGENCY_SHUTDOWNS) {
                centerPaint.textSize = 23f
                centerPaint.color = numeralMajorColor
                canvas.drawText("Екстрені", cx, cy + 6f, centerPaint)
                centerPaint.textSize = 19f
                centerPaint.color = numeralColor
                canvas.drawText("вимкнення", cx, cy + 34f, centerPaint)
            } else if (liveState.nextChangeMinute != null && liveState.secondsUntilNextChange != null) {
                val verb = when (liveState.nextChangeSlotType) {
                    SlotType.POWER_ON -> "Світло о"
                    SlotType.POSSIBLE_OUTAGE -> "Можл. о"
                    SlotType.DEFINITE_OUTAGE -> "Вимкн. о"
                    null -> if (liveState.currentSlotType == SlotType.DEFINITE_OUTAGE) "Світло о" else "Вимкн. о"
                }
                centerPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                centerPaint.textSize = 19f
                centerPaint.color = numeralColor
                canvas.drawText(verb, cx, cy - 12f, centerPaint)

                // Big exact next change time (e.g. 11:30)
                centerPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                centerPaint.textSize = 42f
                centerPaint.color = numeralMajorColor
                canvas.drawText(ScheduleCalculator.formatMinute(liveState.nextChangeMinute), cx, cy + 30f, centerPaint)

                // Countdown delta
                centerPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                centerPaint.textSize = 20f
                centerPaint.color = handColor
                canvas.drawText(
                    "через ${ScheduleCalculator.formatCountdownShortUk(liveState.secondsUntilNextChange)}",
                    cx,
                    cy + 60f,
                    centerPaint
                )
            } else {
                centerPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                centerPaint.textSize = 34f
                centerPaint.color = numeralMajorColor
                canvas.drawText("24 год", cx, cy + 14f, centerPaint)

                centerPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                centerPaint.textSize = 19f
                centerPaint.color = numeralColor
                canvas.drawText("без відключень", cx, cy + 44f, centerPaint)
            }
        }

        return bitmap
    }

    private fun slotColor(type: SlotType, onColor: Int, offColor: Int, possibleColor: Int): Int {
        return when (type) {
            SlotType.POWER_ON -> onColor
            SlotType.DEFINITE_OUTAGE -> offColor
            SlotType.POSSIBLE_OUTAGE -> possibleColor
        }
    }

    private fun drawRingLegendBadges(
        canvas: Canvas,
        sizePx: Int,
        isAfternoon: Boolean,
        highlightActiveHalf: Boolean,
        activeColor: Int,
        mutedColor: Int,
        isDark: Boolean
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 18f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = activeColor
            alpha = if (isDark) 42 else 36
        }
        val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = activeColor
            alpha = 200
            strokeWidth = 2f
        }

        val yCenter = 24f
        val fm = textPaint.fontMetrics
        val textBaseline = yCenter - (fm.ascent + fm.descent) / 2f

        // Top-left: Inner ring (00–12)
        val amActive = highlightActiveHalf && !isAfternoon
        if (amActive) {
            val pillRect = RectF(8f, 6f, 114f, 42f)
            canvas.drawRoundRect(pillRect, 18f, 18f, pillBgPaint)
            canvas.drawRoundRect(pillRect, 18f, 18f, pillBorderPaint)
        }
        val amColor = if (amActive) activeColor else mutedColor
        val amAlpha = if (!highlightActiveHalf) 220 else if (amActive) 255 else 125
        ringPaint.color = mutedColor
        ringPaint.alpha = if (!highlightActiveHalf || amActive) 130 else 80
        ringPaint.strokeWidth = 2.0f
        canvas.drawCircle(24f, yCenter, 9.0f, ringPaint)
        dotPaint.color = amColor
        dotPaint.alpha = amAlpha
        canvas.drawCircle(24f, yCenter, 4.8f, dotPaint)

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = amColor
        textPaint.alpha = amAlpha
        canvas.drawText("00–12", 40f, textBaseline, textPaint)

        // Top-right: Outer ring (12–24)
        val pmActive = highlightActiveHalf && isAfternoon
        if (pmActive) {
            val pillRect = RectF(sizePx - 114f, 6f, sizePx - 8f, 42f)
            canvas.drawRoundRect(pillRect, 18f, 18f, pillBgPaint)
            canvas.drawRoundRect(pillRect, 18f, 18f, pillBorderPaint)
        }
        val pmColor = if (pmActive) activeColor else mutedColor
        val pmAlpha = if (!highlightActiveHalf) 220 else if (pmActive) 255 else 125
        val rightIconX = sizePx - 24f
        ringPaint.color = pmColor
        ringPaint.alpha = pmAlpha
        ringPaint.strokeWidth = if (pmActive) 3.4f else 2.2f
        canvas.drawCircle(rightIconX, yCenter, 9.0f, ringPaint)
        dotPaint.color = mutedColor
        dotPaint.alpha = if (!highlightActiveHalf || pmActive) 130 else 80
        canvas.drawCircle(rightIconX, yCenter, 3.6f, dotPaint)

        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = pmColor
        textPaint.alpha = pmAlpha
        canvas.drawText("12–24", rightIconX - 16f, textBaseline, textPaint)
    }
}
