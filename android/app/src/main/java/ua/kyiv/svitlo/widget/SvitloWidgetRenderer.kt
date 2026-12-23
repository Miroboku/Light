package ua.kyiv.svitlo.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.PathParser
import ua.kyiv.svitlo.data.AppThemeMode
import ua.kyiv.svitlo.data.PowerState
import ua.kyiv.svitlo.data.ScheduleMath
import ua.kyiv.svitlo.ui.SvitloPaths
import kotlin.math.roundToInt

data class WidgetPalette(
    val isDark: Boolean,
    val cardBg: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val primary: Int,
    val primaryFixed: Int,
    val primaryFixedDim: Int,
    val onPrimaryFixed: Int,
    val offFill: Int,
    val onOffFill: Int,
    val outline: Int,
    val outlineVariant: Int,
    val warning: Int,
    val onWarning: Int,
    val warningContainer: Int,
    val surface: Int
)

object SvitloWidgetRenderer {

    fun resolveDark(context: Context, themeMode: AppThemeMode): Boolean = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> {
            val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            nightMask == Configuration.UI_MODE_NIGHT_YES
        }
    }

    fun palette(dark: Boolean): WidgetPalette = if (dark) {
        WidgetPalette(
            isDark = true,
            cardBg = 0xFF1D1C15.toInt(),
            onSurface = 0xFFE7E2D7.toInt(),
            onSurfaceVariant = 0xFFCCC6B7.toInt(),
            primary = 0xFFD8C765.toInt(),
            primaryFixed = 0xFFF6E47E.toInt(),
            primaryFixedDim = 0xFFD8C765.toInt(),
            onPrimaryFixed = 0xFF201C00.toInt(),
            offFill = 0xFF4A473B.toInt(),
            onOffFill = 0xFFE7E2D7.toInt(),
            outline = 0xFF959183.toInt(),
            outlineVariant = 0xFF4A473B.toInt(),
            warning = 0xFFFFB94E.toInt(),
            onWarning = 0xFF452B00.toInt(),
            warningContainer = 0xFF624000.toInt(),
            surface = 0xFF15130D.toInt()
        )
    } else {
        WidgetPalette(
            isDark = false,
            cardBg = 0xFFFFF9ED.toInt(),
            onSurface = 0xFF1D1C15.toInt(),
            onSurfaceVariant = 0xFF4A473B.toInt(),
            primary = 0xFF6B5F00.toInt(),
            primaryFixed = 0xFFF6E47E.toInt(),
            primaryFixedDim = 0xFFD8C765.toInt(),
            onPrimaryFixed = 0xFF201C00.toInt(),
            offFill = 0xFFB0AA9C.toInt(),
            onOffFill = 0xFF1D1C15.toInt(),
            outline = 0xFF7B776A.toInt(),
            outlineVariant = 0xFFCCC6B7.toInt(),
            warning = 0xFF825500.toInt(),
            onWarning = 0xFFFFFFFF.toInt(),
            warningContainer = 0xFFFFDDB2.toInt(),
            surface = 0xFFFFF9ED.toInt()
        )
    }

    fun renderBadgeBitmap(
        state: PowerState,
        palette: WidgetPalette,
        sizePx: Int = 112
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        val shapeColor: Int
        val iconColor: Int
        when (state) {
            PowerState.ON -> {
                shapeColor = palette.primaryFixed
                iconColor = palette.onPrimaryFixed
            }
            PowerState.OFF -> {
                shapeColor = palette.offFill
                iconColor = palette.onOffFill
            }
            PowerState.MAYBE -> {
                shapeColor = palette.warningContainer
                iconColor = palette.warning
            }
            PowerState.UNKNOWN -> {
                shapeColor = palette.outlineVariant
                iconColor = palette.onSurface
            }
        }

        paint.color = shapeColor
        val shapeStr = SvitloPaths.shapeFor(state)
        if (shapeStr != null) {
            val shapePath = PathParser.createPathFromPathData(shapeStr)
            val m = Matrix().apply { setScale(sizePx / 100f, sizePx / 100f) }
            shapePath.transform(m)
            canvas.drawPath(shapePath, paint)
        } else {
            canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, paint)
        }

        paint.color = iconColor
        val iconStr = SvitloPaths.iconFor(state)
        val iconPath = PathParser.createPathFromPathData(iconStr)
        val iconSize = sizePx * 0.52f
        val offset = (sizePx - iconSize) / 2f
        val iconMatrix = Matrix().apply {
            postTranslate(0f, 960f)
            postScale(iconSize / 960f, iconSize / 960f)
            postTranslate(offset, offset)
        }
        iconPath.transform(iconMatrix)
        canvas.drawPath(iconPath, paint)

        return bmp
    }

    fun renderTimelineBitmap(
        halves: List<PowerState>,
        nowMin: Int,
        palette: WidgetPalette,
        widthPx: Int = 900,
        heightPx: Int = 128
    ): Bitmap {
        val w = widthPx.coerceAtLeast(320)
        val h = heightPx.coerceAtLeast(96)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val stripHeight = (h * 0.56f).roundToInt().toFloat()
        val tickTop = stripHeight + 6f
        val labelBase = h - 6f
        val radius = stripHeight * 0.24f
        val gapHalf = (w * 0.0025f).coerceIn(1.5f, 3f)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (stripHeight * 0.065f).coerceIn(3f, 5f)
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        val runs = ScheduleMath.runs(halves)
        for (run in runs) {
            val left = (run.fromMin / 1440f) * w + if (run.fromMin > 0) gapHalf else 0f
            val right = (run.toMin / 1440f) * w - if (run.toMin < 1440) gapHalf else 0f
            if (right <= left) continue

            val isPast = run.toMin <= nowMin
            val alpha = if (isPast) 115 else 255
            val rect = RectF(left, 0f, right, stripHeight)

            when (run.state) {
                PowerState.ON -> {
                    fillPaint.color = palette.primaryFixed
                    fillPaint.alpha = alpha
                    canvas.drawRoundRect(rect, radius, radius, fillPaint)
                    dotPaint.color = palette.onPrimaryFixed
                    dotPaint.alpha = if (isPast) 52 else 115
                }
                PowerState.OFF -> {
                    fillPaint.color = palette.offFill
                    fillPaint.alpha = alpha
                    canvas.drawRoundRect(rect, radius, radius, fillPaint)
                    dotPaint.color = palette.onOffFill
                    dotPaint.alpha = if (isPast) 52 else 115
                }
                PowerState.MAYBE -> {
                    val halfStroke = strokePaint.strokeWidth / 2f
                    val insetRect = RectF(
                        rect.left + halfStroke,
                        rect.top + halfStroke,
                        rect.right - halfStroke,
                        rect.bottom - halfStroke
                    )
                    strokePaint.color = palette.warning
                    strokePaint.alpha = alpha
                    canvas.drawRoundRect(insetRect, radius, radius, strokePaint)
                    dotPaint.color = palette.warning
                    dotPaint.alpha = if (isPast) 90 else 190
                }
                PowerState.UNKNOWN -> {
                    val halfStroke = strokePaint.strokeWidth / 2f
                    val insetRect = RectF(
                        rect.left + halfStroke,
                        rect.top + halfStroke,
                        rect.right - halfStroke,
                        rect.bottom - halfStroke
                    )
                    strokePaint.color = palette.outlineVariant
                    strokePaint.alpha = alpha
                    canvas.drawRoundRect(insetRect, radius, radius, strokePaint)
                    dotPaint.color = palette.outlineVariant
                    dotPaint.alpha = if (isPast) 90 else 180
                }
            }

            // Hour stop dots inside each segment
            var hour = (run.fromMin / 60) + 1
            val dotRadius = (stripHeight * 0.045f).coerceIn(2f, 3.5f)
            val dotY = stripHeight / 2f
            while (hour * 60 < run.toMin) {
                val x = (hour * 60 / 1440f) * w
                if (x > left + dotRadius * 2 && x < right - dotRadius * 2) {
                    canvas.drawCircle(x, dotY, dotRadius, dotPaint)
                }
                hour++
            }
        }

        // Current time marker line
        val nowX = (nowMin / 1440f) * w
        val nowWidth = (w * 0.0055f).coerceIn(3f, 5.5f)
        fillPaint.color = palette.onSurface
        fillPaint.alpha = 255
        canvas.drawRoundRect(
            RectF(nowX - nowWidth / 2f, 0f, nowX + nowWidth / 2f, stripHeight),
            nowWidth / 2f,
            nowWidth / 2f,
            fillPaint
        )

        // Hour ticks and labels (00, 03, 06, 09, 12, 15, 18, 21, 24)
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2f }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (h * 0.23f).coerceIn(22f, 32f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val currentHour = nowMin / 60
        for (hour in 0..24) {
            val x = ((hour / 24f) * w).coerceIn(1f, w - 1f)
            val major = hour % 6 == 0
            val medium = hour % 3 == 0
            val tickLen = when {
                major -> 12f
                medium -> 9f
                else -> 5f
            }
            tickPaint.color = if (major) palette.outline else palette.outlineVariant
            canvas.drawLine(x, tickTop, x, tickTop + tickLen, tickPaint)

            if (medium) {
                val isCurrentBucket = currentHour == hour
                textPaint.color = if (isCurrentBucket) palette.primary else palette.onSurfaceVariant
                textPaint.typeface = if (isCurrentBucket) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                textPaint.textAlign = when (hour) {
                    0 -> Paint.Align.LEFT
                    24 -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
                canvas.drawText("%02d".format(hour), x, labelBase, textPaint)
            }
        }

        return bmp
    }
}
