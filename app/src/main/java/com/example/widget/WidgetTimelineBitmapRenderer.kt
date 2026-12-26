package com.example.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.example.data.model.SlotType
import com.example.data.model.TimeSlot
import com.example.domain.ScheduleCalculator

object WidgetTimelineBitmapRenderer {

    private data class TransitionMarker(
        val minute: Int,
        val targetType: SlotType,
        val fromType: SlotType
    )

    private data class PlacedCallout(
        val marker: TransitionMarker,
        val rawX: Float,
        val clampedX: Float,
        val row: Int, // 0 = lower row (closer to bar), 1 = upper row
        val pillRect: RectF,
        val label: String,
        val baselineY: Float,
        val accentColor: Int,
        val textColor: Int
    )

    fun render(
        slots: List<TimeSlot>,
        currentMinuteOfDay: Int,
        isDark: Boolean,
        showCurrentTimeNeedle: Boolean = true,
        widthPx: Int = 960,
        heightPx: Int = 188
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val normalized = ScheduleCalculator.normalizeSlots(slots)
        val halfHours = ScheduleCalculator.toHalfHourArray(normalized)

        val padH = 26f
        val barTop = 76f
        val barHeight = 52f
        val barBottom = barTop + barHeight
        val barWidth = widthPx - padH * 2f
        val radius = 14f

        val onColor = if (isDark) Color.parseColor("#10B981") else Color.parseColor("#059669")
        val offColor = if (isDark) Color.parseColor("#EF4444") else Color.parseColor("#DC2626")
        val possibleColor = if (isDark) Color.parseColor("#F59E0B") else Color.parseColor("#D97706")
        val hourDividerColor = if (isDark) Color.parseColor("#880B0F17") else Color.parseColor("#88FFFFFF")
        val halfHourTickColor = if (isDark) Color.parseColor("#550B0F17") else Color.parseColor("#55FFFFFF")
        val axisTickColor = if (isDark) Color.parseColor("#64748B") else Color.parseColor("#94A3B8")
        val tickTextColor = if (isDark) Color.parseColor("#CBD5E1") else Color.parseColor("#334155")
        val needleColor = if (isDark) Color.parseColor("#FFFFB703") else Color.parseColor("#0F172A")
        val pillBgDark = Color.parseColor("#FF1E293B")
        val pillBgLight = Color.parseColor("#FFE2E8F0")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val clipPath = Path().apply {
            addRoundRect(RectF(padH, barTop, padH + barWidth, barBottom), radius, radius, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(clipPath)

        val cellW = barWidth / 48f
        for (i in 0 until 48) {
            paint.color = when (halfHours[i]) {
                SlotType.POWER_ON -> onColor
                SlotType.DEFINITE_OUTAGE -> offColor
                SlotType.POSSIBLE_OUTAGE -> possibleColor
            }
            val left = padH + i * cellW
            val right = left + cellW + 1f
            canvas.drawRect(left, barTop, right, barBottom, paint)
        }

        // Crisp 1-hour dividers and subtle 30-min (:30) sub-notches so 11:30 / 17:30 are visually exact
        for (step in 1 until 48) {
            val x = padH + (step / 48f) * barWidth
            if (step % 2 == 0) {
                val hour = step / 2
                paint.color = hourDividerColor
                paint.strokeWidth = if (hour % 6 == 0) 2.8f else 1.8f
                canvas.drawLine(x, barTop, x, barBottom, paint)
            } else {
                paint.color = halfHourTickColor
                paint.strokeWidth = 1.4f
                canvas.drawLine(x, barTop, x, barTop + 11f, paint)
                canvas.drawLine(x, barBottom - 11f, x, barBottom, paint)
            }
        }
        canvas.restore()

        // Outer border of timeline bar
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = if (isDark) Color.parseColor("#33FFFFFF") else Color.parseColor("#220F172A")
        }
        canvas.drawRoundRect(RectF(padH, barTop, padH + barWidth, barBottom), radius, radius, borderPaint)

        // Exact transition boundary callouts above the bar (e.g., "10:30", "11:00", "17:30", "18:00")
        val transitions = mutableListOf<TransitionMarker>()
        for (i in 1 until normalized.size) {
            val prev = normalized[i - 1]
            val curr = normalized[i]
            if (prev.type != curr.type && curr.startMinute in 1..1439) {
                transitions.add(
                    TransitionMarker(
                        minute = curr.startMinute,
                        targetType = curr.type,
                        fromType = prev.type
                    )
                )
            }
        }

        val calloutTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 21f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val placedRow0 = mutableListOf<Pair<Float, Float>>() // lower row (closer to bar)
        val placedRow1 = mutableListOf<Pair<Float, Float>>() // upper row
        val placedCallouts = mutableListOf<PlacedCallout>()

        val row0PillTop = 34f
        val row0PillBottom = 60f
        val row1PillTop = 2f
        val row1PillBottom = 28f
        val fm = calloutTextPaint.fontMetrics
        val vOffset = -(fm.ascent + fm.descent) / 2f
        val horizontalGap = 6f

        // Always draw exact boundary ticks & dots on the bar first; place pills collision-free across 2 rows
        // Prioritize definite outage starts and power restoration so they sit on the closer lower row when crowded
        val prioritized = transitions.sortedWith(
            compareByDescending<TransitionMarker> { marker ->
                when (marker.targetType) {
                    SlotType.DEFINITE_OUTAGE -> 3
                    SlotType.POWER_ON -> 2
                    SlotType.POSSIBLE_OUTAGE -> 1
                }
            }.thenBy { it.minute }
        )

        for (marker in transitions) {
            val rawX = padH + (marker.minute / 1440f) * barWidth
            val accentColor = when (marker.targetType) {
                SlotType.DEFINITE_OUTAGE -> offColor
                SlotType.POSSIBLE_OUTAGE -> possibleColor
                SlotType.POWER_ON -> onColor
            }
            paint.color = accentColor
            paint.strokeWidth = 3f
            canvas.drawLine(rawX, barTop - 10f, rawX, barTop + 6f, paint)
            canvas.drawCircle(rawX, barTop, 4.5f, paint)
        }

        for (marker in prioritized) {
            val rawX = padH + (marker.minute / 1440f) * barWidth
            val label = ScheduleCalculator.formatMinute(marker.minute)
            val textWidth = calloutTextPaint.measureText(label)
            val halfPillW = textWidth / 2f + 8f
            val clampedX = rawX.coerceIn(padH + halfPillW, widthPx - padH - halfPillW)
            val left = clampedX - halfPillW
            val right = clampedX + halfPillW

            val fitsRow0 = placedRow0.none { (l, r) -> left < r + horizontalGap && right > l - horizontalGap }
            val fitsRow1 = placedRow1.none { (l, r) -> left < r + horizontalGap && right > l - horizontalGap }

            val chosenRow = when {
                fitsRow0 -> 0
                fitsRow1 -> 1
                else -> -1
            }
            if (chosenRow == -1) continue

            if (chosenRow == 0) {
                placedRow0.add(left to right)
            } else {
                placedRow1.add(left to right)
            }

            val pillTop = if (chosenRow == 0) row0PillTop else row1PillTop
            val pillBottom = if (chosenRow == 0) row0PillBottom else row1PillBottom
            val baselineY = (pillTop + pillBottom) / 2f + vOffset

            val accentColor = when (marker.targetType) {
                SlotType.DEFINITE_OUTAGE -> offColor
                SlotType.POSSIBLE_OUTAGE -> possibleColor
                SlotType.POWER_ON -> onColor
            }
            val textColor = when (marker.targetType) {
                SlotType.DEFINITE_OUTAGE ->
                    if (isDark) Color.parseColor("#FCA5A5") else Color.parseColor("#B91C1C")
                SlotType.POSSIBLE_OUTAGE ->
                    if (isDark) Color.parseColor("#FDE68A") else Color.parseColor("#B45309")
                SlotType.POWER_ON ->
                    if (isDark) Color.parseColor("#6EE7B7") else Color.parseColor("#047857")
            }

            placedCallouts.add(
                PlacedCallout(
                    marker = marker,
                    rawX = rawX,
                    clampedX = clampedX,
                    row = chosenRow,
                    pillRect = RectF(left, pillTop, right, pillBottom),
                    label = label,
                    baselineY = baselineY,
                    accentColor = accentColor,
                    textColor = textColor
                )
            )
        }

        // Draw subtle vertical leader stems from upper-row pills first (so lower-row pills sit cleanly in front)
        for (callout in placedCallouts) {
            if (callout.row == 1) {
                paint.color = callout.accentColor
                paint.alpha = 150
                paint.strokeWidth = 1.8f
                canvas.drawLine(callout.rawX, callout.pillRect.bottom, callout.rawX, barTop - 8f, paint)
                paint.alpha = 255
            }
        }

        // Draw upper-row pills then lower-row pills (zero overlap guaranteed)
        for (callout in placedCallouts.sortedByDescending { it.row }) {
            paint.color = if (isDark) pillBgDark else pillBgLight
            canvas.drawRoundRect(callout.pillRect, 8f, 8f, paint)

            borderPaint.color = callout.accentColor
            borderPaint.strokeWidth = 1.6f
            canvas.drawRoundRect(callout.pillRect, 8f, 8f, borderPaint)

            calloutTextPaint.color = callout.textColor
            canvas.drawText(callout.label, callout.clampedX, callout.baselineY, calloutTextPaint)
        }

        // Current-time needle indicator
        if (showCurrentTimeNeedle) {
            val nowFraction = currentMinuteOfDay.coerceIn(0, 1440) / 1440f
            val needleX = padH + nowFraction * barWidth
            paint.color = Color.WHITE
            paint.strokeWidth = 7f
            canvas.drawLine(needleX, barTop - 6f, needleX, barBottom + 8f, paint)
            paint.color = needleColor
            paint.strokeWidth = 3.5f
            canvas.drawLine(needleX, barTop - 6f, needleX, barBottom + 8f, paint)
            canvas.drawCircle(needleX, barBottom + 4f, 5f, paint)
        }

        // Crisp 2-hour axis ticks & labels: 00, 02, 04, ..., 24
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tickTextColor
            textSize = 23f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val labelY = barBottom + 38f
        for (hour in 0..24) {
            val x = padH + (hour / 24f) * barWidth
            paint.color = axisTickColor
            if (hour % 2 == 0) {
                paint.strokeWidth = if (hour % 6 == 0) 2.5f else 1.8f
                canvas.drawLine(x, barBottom + 3f, x, barBottom + 13f, paint)
                val label = String.format(java.util.Locale.US, "%02d", hour)
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.color = if (hour % 6 == 0) {
                    if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
                } else {
                    tickTextColor
                }
                canvas.drawText(label, x, labelY, textPaint)
            } else {
                paint.strokeWidth = 1.2f
                canvas.drawLine(x, barBottom + 3f, x, barBottom + 8f, paint)
            }
        }

        return bitmap
    }

    /**
     * Renders a sleek, compact 24-hour timeline strip designed for small home screen widgets
     * (2x2 square tile, 3x1 horizontal strip, and 2x1 mini badge).
     */
    fun renderCompactStrip(
        slots: List<TimeSlot>,
        currentMinuteOfDay: Int,
        isDark: Boolean,
        showCurrentTimeNeedle: Boolean = true,
        showHourLabels: Boolean = true,
        widthPx: Int = 560,
        heightPx: Int = 62
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val normalized = ScheduleCalculator.normalizeSlots(slots)
        val halfHours = ScheduleCalculator.toHalfHourArray(normalized)

        val padH = if (showHourLabels) 16f else 4f
        val barTop = if (showHourLabels) 5f else 3f
        val barHeight = if (showHourLabels) (heightPx * 0.46f).coerceAtLeast(18f) else (heightPx - 6f).coerceAtLeast(12f)
        val barBottom = barTop + barHeight
        val barWidth = (widthPx - padH * 2f).coerceAtLeast(10f)
        val radius = (barHeight / 2.2f).coerceAtMost(12f)

        val onColor = if (isDark) Color.parseColor("#10B981") else Color.parseColor("#059669")
        val offColor = if (isDark) Color.parseColor("#EF4444") else Color.parseColor("#DC2626")
        val possibleColor = if (isDark) Color.parseColor("#F59E0B") else Color.parseColor("#D97706")
        val dividerColor = if (isDark) Color.parseColor("#770B0F17") else Color.parseColor("#77FFFFFF")
        val needleColor = if (isDark) Color.parseColor("#FFFFB703") else Color.parseColor("#0F172A")
        val tickTextColor = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val clipPath = Path().apply {
            addRoundRect(RectF(padH, barTop, padH + barWidth, barBottom), radius, radius, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(clipPath)
        val cellW = barWidth / 48f
        for (i in 0 until 48) {
            paint.color = when (halfHours[i]) {
                SlotType.POWER_ON -> onColor
                SlotType.DEFINITE_OUTAGE -> offColor
                SlotType.POSSIBLE_OUTAGE -> possibleColor
            }
            val left = padH + i * cellW
            canvas.drawRect(left, barTop, left + cellW + 1f, barBottom, paint)
        }
        // Subtle 6-hour & 2-hour dividers
        for (hour in 2 until 24 step 2) {
            val x = padH + (hour / 24f) * barWidth
            paint.color = dividerColor
            paint.strokeWidth = if (hour % 6 == 0) 2.2f else 1.0f
            canvas.drawLine(x, barTop, x, barBottom, paint)
        }
        canvas.restore()

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = if (isDark) Color.parseColor("#33FFFFFF") else Color.parseColor("#220F172A")
        }
        canvas.drawRoundRect(RectF(padH, barTop, padH + barWidth, barBottom), radius, radius, borderPaint)

        if (showCurrentTimeNeedle) {
            val nowFraction = currentMinuteOfDay.coerceIn(0, 1440) / 1440f
            val needleX = padH + nowFraction * barWidth
            paint.color = Color.WHITE
            paint.strokeWidth = 6f
            canvas.drawLine(needleX, barTop - 3f, needleX, barBottom + 3f, paint)
            paint.color = needleColor
            paint.strokeWidth = 3f
            canvas.drawLine(needleX, barTop - 3f, needleX, barBottom + 3f, paint)
        }

        if (showHourLabels) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tickTextColor
                textSize = (heightPx * 0.34f).coerceIn(14f, 22f)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val labelY = (heightPx - 3f).coerceAtLeast(barBottom + textPaint.textSize)
            for (hour in listOf(0, 6, 12, 18, 24)) {
                val x = padH + (hour / 24f) * barWidth
                textPaint.textAlign = when (hour) {
                    0 -> Paint.Align.LEFT
                    24 -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
                canvas.drawText(String.format(java.util.Locale.US, "%02d", hour), x, labelY, textPaint)
            }
        }

        return bitmap
    }
}
