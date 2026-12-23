package ua.kyiv.svitlo.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kyiv.svitlo.data.DaySchedule
import ua.kyiv.svitlo.data.DaySource
import ua.kyiv.svitlo.data.MirrorStatus
import ua.kyiv.svitlo.data.MirrorUiState
import ua.kyiv.svitlo.data.PeriodModel
import ua.kyiv.svitlo.data.PowerRun
import ua.kyiv.svitlo.data.PowerState
import ua.kyiv.svitlo.data.ScheduleMath
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun HeroCard(
    model: PeriodModel?,
    busy: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalSvitloColors.current
    val state = model?.current ?: PowerState.UNKNOWN

    val bg: Color
    val fg: Color
    val ink: Color
    val onInk: Color
    when (state) {
        PowerState.ON -> {
            bg = colors.primaryFixed
            fg = colors.onPrimaryFixed
            ink = colors.primaryFixedDim
            onInk = colors.onPrimaryFixed
        }
        PowerState.OFF -> {
            bg = colors.surfaceContainerHighest
            fg = colors.onSurface
            ink = colors.outline
            onInk = colors.surface
        }
        PowerState.MAYBE -> {
            bg = colors.warningContainer
            fg = colors.onWarningContainer
            ink = colors.warning
            onInk = colors.onWarning
        }
        PowerState.UNKNOWN -> {
            bg = colors.surfaceContainerHigh
            fg = colors.onSurface
            ink = colors.outlineVariant
            onInk = colors.onSurface
        }
    }

    val stateTitle = if (model == null && busy) "Завантаження" else ScheduleMath.stateText(state)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(bg)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ExpressiveShapeBadge(
                state = state,
                shapeColor = ink,
                iconColor = onInk,
                size = 76.dp,
                iconSize = 38.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Зараз",
                    color = fg.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stateTitle,
                    color = fg,
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (model != null) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = ScheduleMath.nextText(model),
                    color = fg,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Normal
                )
                if (model.nextMin != null) {
                    Text(
                        text = "через ${ScheduleMath.fmtDuration(model.nextMin - model.nowMin)}",
                        color = fg.copy(alpha = 0.85f),
                        fontSize = 16.sp,
                        lineHeight = 24.sp
                    )
                }
            }

            val events = model.events.take(4)
            if (events.isNotEmpty() || !model.withTomorrow) {
                Text(
                    text = "Далі",
                    color = fg.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (event in events) {
                        EventRow(
                            iconPath = SvitloPaths.iconFor(event.state),
                            time = ScheduleMath.eventTime(event.atMin),
                            text = ScheduleMath.eventText(event),
                            fg = fg,
                            tonal = true
                        )
                    }
                    if (!model.withTomorrow) {
                        EventRow(
                            iconPath = SvitloPaths.EVENT_UPCOMING,
                            time = null,
                            text = "Графік на завтра ще не опубліковано",
                            fg = fg,
                            tonal = false
                        )
                    }
                }
            }

            if (model.nextMin != null && state != PowerState.UNKNOWN) {
                val span = (model.nextMin - model.startMin).coerceAtLeast(1)
                val progress = ((model.nowMin - model.startMin).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                WavyProgressBar(
                    progress = progress,
                    color = fg,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = ScheduleMath.fmtTime(model.startMin),
                        color = fg.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (model.nextMin >= 1440) {
                            "завтра ${ScheduleMath.fmtTime(model.nextMin - 1440)}"
                        } else {
                            ScheduleMath.fmtTime(model.nextMin)
                        },
                        color = fg.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun EventRow(
    iconPath: String,
    time: String?,
    text: String,
    fg: Color,
    tonal: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (tonal) fg.copy(alpha = 0.08f) else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SymbolIcon(pathData = iconPath, tint = fg, size = 20.dp)
        if (time != null) {
            Text(
                text = time,
                color = fg,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Text(
            text = text,
            color = fg.copy(alpha = 0.9f),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun WavyProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.height(10.dp)) {
        val w = size.width
        val cy = size.height / 2f
        val strokePx = 4.dp.toPx()
        val amp = 3.dp.toPx()
        val period = 32.dp.toPx()
        val gap = 6.dp.toPx()
        val endX = (w * progress).coerceIn(0f, w)

        if (endX > 1f) {
            val activePath = Path()
            val step = 2f
            var x = 0f
            activePath.moveTo(0f, cy)
            while (x <= endX) {
                val y = cy + amp * sin((x / period) * 2.0 * PI).toFloat()
                activePath.lineTo(x, y)
                x += step
            }
            val lastY = cy + amp * sin((endX / period) * 2.0 * PI).toFloat()
            activePath.lineTo(endX, lastY)
            drawPath(
                path = activePath,
                color = color,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        val trackStart = if (endX > 1f) (endX + gap).coerceAtMost(w) else 0f
        if (trackStart < w - 2f) {
            drawLine(
                color = color.copy(alpha = 0.22f),
                start = Offset(trackStart, cy),
                end = Offset(w, cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }

        drawCircle(
            color = color,
            radius = 2.dp.toPx(),
            center = Offset((w - 2.dp.toPx()).coerceAtLeast(0f), cy)
        )
    }
}

enum class NoticeTone { NEUTRAL, WARNING, ERROR }

@Composable
fun NoticeCard(
    tone: NoticeTone,
    iconPath: String,
    title: String,
    lines: List<String>,
    actionLabel: String? = null,
    filledAction: Boolean = false,
    onAction: (() -> Unit)? = null
) {
    val colors = LocalSvitloColors.current
    val (bg, fg) = when (tone) {
        NoticeTone.ERROR -> colors.errorContainer to colors.onErrorContainer
        NoticeTone.WARNING -> colors.warningContainer to colors.onWarningContainer
        NoticeTone.NEUTRAL -> colors.surfaceContainerHigh to colors.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SymbolIcon(pathData = iconPath, tint = fg, size = 24.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = fg,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Medium
            )
            for (line in lines.filter { it.isNotBlank() }) {
                Text(
                    text = line,
                    color = fg.copy(alpha = 0.9f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(20.dp),
                    colors = if (filledAction) {
                        ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        )
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer
                        )
                    }
                ) {
                    Text(text = actionLabel, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun UpdateNoticeCard(
    release: ua.kyiv.svitlo.data.AppReleaseInfo,
    downloadState: ua.kyiv.svitlo.data.UpdateDownloadState,
    onInstallClick: () -> Unit,
    onDismiss: (() -> Unit)? = null
) {
    val colors = LocalSvitloColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SymbolIcon(
                pathData = SvitloPaths.SYNC,
                tint = colors.primary,
                size = 18.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Нова версія ${release.versionName}",
                    color = colors.onSurface,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = when (downloadState) {
                    is ua.kyiv.svitlo.data.UpdateDownloadState.Downloading ->
                        if (downloadState.progressPercent > 0) "Завантаження… ${downloadState.progressPercent}%" else "Завантаження…"
                    is ua.kyiv.svitlo.data.UpdateDownloadState.Error -> downloadState.message
                    ua.kyiv.svitlo.data.UpdateDownloadState.Idle -> "Оновлення без переходу на GitHub"
                }
                Text(
                    text = sub,
                    color = if (downloadState is ua.kyiv.svitlo.data.UpdateDownloadState.Error) colors.error else colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (downloadState !is ua.kyiv.svitlo.data.UpdateDownloadState.Downloading) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.secondaryContainer)
                        .clickable(onClick = onInstallClick)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (downloadState is ua.kyiv.svitlo.data.UpdateDownloadState.Error) "Ще раз" else "Оновити",
                        color = colors.onSecondaryContainer,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (onDismiss != null) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "✕",
                            color = colors.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (downloadState is ua.kyiv.svitlo.data.UpdateDownloadState.Downloading) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { (downloadState.progressPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = colors.primary,
                trackColor = colors.outlineVariant.copy(alpha = 0.4f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayCard(
    title: String,
    subtitle: String,
    day: DaySchedule,
    nowMin: Int?,
    bigStrip: Boolean,
    onSegmentTap: ((PowerRun) -> Unit)? = null
) {
    val colors = LocalSvitloColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainerLow)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                color = colors.onSurface,
                fontSize = 22.sp,
                lineHeight = 28.sp
            )
            Text(
                text = subtitle,
                color = colors.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }

        when (day.source) {
            DaySource.FACT -> {
                val summary = ScheduleMath.offSummary(day.halves)
                val onMin = day.halves.count { it == PowerState.ON } * 30
                val offText = if (summary.offMinutes > 0) {
                    "Без світла ${ScheduleMath.fmtDuration(summary.offMinutes)} · ${summary.offRuns.size} ${ScheduleMath.outagesWord(summary.offRuns.size)}"
                } else {
                    "Без відключень"
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TotalBadge(
                        iconPath = SvitloPaths.POWER_OFF,
                        text = offText,
                        bg = colors.offFill,
                        fg = colors.onOffFill
                    )
                    if (onMin > 0) {
                        TotalBadge(
                            iconPath = SvitloPaths.BOLT,
                            text = "Зі світлом ${ScheduleMath.fmtDuration(onMin)}",
                            bg = colors.primaryFixed,
                            fg = colors.onPrimaryFixed
                        )
                    }
                }
            }
            DaySource.PRESET -> {
                Text(
                    text = "Графік ще не опубліковано. Показано можливі відключення з тижневого графіка.",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
            DaySource.NONE -> {
                Text(
                    text = "Даних на цей день немає.",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TimelineStrip(
                halves = day.halves,
                nowMin = nowMin,
                height = if (bigStrip) 56.dp else 44.dp,
                cornerRadius = 12.dp,
                showLabels = true,
                showDuration = bigStrip,
                onSegmentTap = onSegmentTap
            )
            HourAxis(nowMin = nowMin)
        }

        if (day.source == DaySource.FACT) {
            val items = ScheduleMath.runs(day.halves).filter {
                it.state == PowerState.OFF || it.state == PowerState.MAYBE
            }
            if (items.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (run in items) {
                        OutageChip(run = run, nowMin = nowMin)
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalBadge(
    iconPath: String,
    text: String,
    bg: Color,
    fg: Color
) {
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SymbolIcon(pathData = iconPath, tint = fg, size = 18.dp)
        Text(
            text = text,
            color = fg,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun OutageChip(
    run: PowerRun,
    nowMin: Int?
) {
    val colors = LocalSvitloColors.current
    val isNow = nowMin != null && nowMin >= run.fromMin && nowMin < run.toMin
    val isPast = nowMin != null && nowMin >= run.toMin
    val dur = ScheduleMath.fmtDuration(run.toMin - run.fromMin)
    val meta = when {
        isNow -> "зараз · ще ${ScheduleMath.fmtDuration(run.toMin - nowMin!!)}"
        isPast -> "минуло"
        nowMin != null -> "$dur · через ${ScheduleMath.fmtDuration(run.fromMin - nowMin)}"
        else -> dur
    }

    val bg = if (isNow) colors.secondaryContainer else Color.Transparent
    val fg = when {
        isNow -> colors.onSecondaryContainer
        isPast -> colors.onSurfaceVariant
        else -> colors.onSurface
    }
    val metaColor = if (isNow) colors.onSecondaryContainer else colors.onSurfaceVariant
    val iconColor = when {
        run.state == PowerState.MAYBE -> colors.warning
        isNow -> colors.onSecondaryContainer
        isPast -> colors.onSurfaceVariant.copy(alpha = 0.6f)
        else -> colors.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = if (isNow) null else BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .height(32.dp)
                .padding(start = 8.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SymbolIcon(pathData = SvitloPaths.iconFor(run.state), tint = iconColor, size = 18.dp)
            Text(
                text = ScheduleMath.rangeText(run),
                color = fg,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = meta,
                color = metaColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TimelineStrip(
    halves: List<PowerState>,
    nowMin: Int?,
    height: Dp,
    cornerRadius: Dp,
    showLabels: Boolean,
    showDuration: Boolean,
    modifier: Modifier = Modifier,
    onSegmentTap: ((PowerRun) -> Unit)? = null
) {
    val colors = LocalSvitloColors.current
    val runs = ScheduleMath.runs(halves)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val totalWidth = maxWidth
        val totalPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)

        for (run in runs) {
            val leftFrac = run.fromMin / 1440f
            val widthFrac = (run.toMin - run.fromMin) / 1440f
            val insetL = if (run.fromMin > 0) 1.dp else 0.dp
            val insetR = if (run.toMin < 1440) 1.dp else 0.dp
            val segLeft = totalWidth * leftFrac + insetL
            val segWidth = (totalWidth * widthFrac - insetL - insetR).coerceAtLeast(1.dp)
            val isPast = nowMin != null && run.toMin <= nowMin

            val bg: Color
            val fg: Color
            val borderColor: Color?
            val iconColor: Color
            val dotColor: Color
            when (run.state) {
                PowerState.ON -> {
                    bg = colors.primaryFixed
                    fg = colors.onPrimaryFixed
                    borderColor = null
                    iconColor = fg
                    dotColor = fg.copy(alpha = 0.45f)
                }
                PowerState.OFF -> {
                    bg = colors.offFill
                    fg = colors.onOffFill
                    borderColor = null
                    iconColor = fg
                    dotColor = fg.copy(alpha = 0.45f)
                }
                PowerState.MAYBE -> {
                    bg = Color.Transparent
                    fg = colors.onSurface
                    borderColor = colors.warning
                    iconColor = colors.warning
                    dotColor = colors.warning.copy(alpha = 0.8f)
                }
                PowerState.UNKNOWN -> {
                    bg = Color.Transparent
                    fg = colors.onSurfaceVariant
                    borderColor = colors.outlineVariant
                    iconColor = colors.outlineVariant
                    dotColor = colors.outlineVariant.copy(alpha = 0.8f)
                }
            }

            Box(
                modifier = Modifier
                    .offset(x = segLeft)
                    .width(segWidth)
                    .fillMaxHeight()
                    .alpha(if (isPast) 0.45f else 1f)
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(bg)
                    .then(
                        if (borderColor != null) {
                            Modifier.border(2.dp, borderColor, RoundedCornerShape(cornerRadius))
                        } else {
                            Modifier
                        }
                    )
                    .then(
                        if (onSegmentTap != null) {
                            Modifier.clickable { onSegmentTap(run) }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Hour stop dots inside each segment
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val runSpan = (run.toMin - run.fromMin).toFloat().coerceAtLeast(1f)
                    val firstHour = (run.fromMin / 60) + 1
                    var h = firstHour
                    val dotRadius = 1.75.dp.toPx()
                    val dotY = if (showLabels) size.height - 7.dp.toPx() else size.height / 2f
                    while (h * 60 < run.toMin) {
                        val frac = (h * 60 - run.fromMin) / runSpan
                        drawCircle(
                            color = dotColor,
                            radius = dotRadius,
                            center = Offset(size.width * frac, dotY)
                        )
                        h++
                    }
                }

                if (showLabels) {
                    val range = ScheduleMath.rangeText(run)
                    val dur = ScheduleMath.fmtDuration(run.toMin - run.fromMin)
                    when {
                        segWidth >= 116.dp -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                SymbolIcon(
                                    pathData = SvitloPaths.iconFor(run.state),
                                    tint = iconColor,
                                    size = 18.dp
                                )
                                Column {
                                    Text(
                                        text = range,
                                        color = fg,
                                        fontSize = 12.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    if (showDuration) {
                                        Text(
                                            text = dur,
                                            color = fg.copy(alpha = 0.85f),
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        segWidth >= 82.dp -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = range,
                                    color = fg,
                                    fontSize = 12.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                                if (showDuration) {
                                    Text(
                                        text = dur,
                                        color = fg.copy(alpha = 0.85f),
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        segWidth >= 26.dp -> {
                            SymbolIcon(
                                pathData = SvitloPaths.iconFor(run.state),
                                tint = iconColor,
                                size = 18.dp
                            )
                        }
                    }
                }
            }
        }

        if (nowMin != null) {
            val nowX = (totalPx * (nowMin / 1440f)).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(nowX - 1.dp.roundToPx(), 0) }
                    .width(2.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(1.dp))
                    .background(colors.onSurface)
            )
        }
    }
}

@Composable
fun HourAxis(
    nowMin: Int?,
    modifier: Modifier = Modifier
) {
    val colors = LocalSvitloColors.current
    val currentHour = nowMin?.div(60) ?: -1

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        ) {
            val w = size.width
            for (h in 0..24) {
                val x = (w * (h / 24f)).coerceIn(0.5.dp.toPx(), w - 0.5.dp.toPx())
                val major = h % 6 == 0
                val odd = h % 2 == 1
                val tickHeight = when {
                    major -> 8.dp.toPx()
                    odd -> 6.dp.toPx()
                    else -> 3.6.dp.toPx()
                }
                drawLine(
                    color = if (major) colors.outline else colors.outlineVariant,
                    start = Offset(x, 0f),
                    end = Offset(x, tickHeight),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }

        Spacer(modifier = Modifier.height(1.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        ) {
            val totalPx = constraints.maxWidth.toFloat()
            for (h in 0..24) {
                val isOdd = h % 2 == 1
                val isNow = h == currentHour
                val label = "%02d".format(h)
                val xPx = (totalPx * (h / 24f)).roundToInt()
                val yOffset = if (isOdd) 14.dp else 0.dp
                Box(
                    modifier = Modifier
                        .offset {
                            val halfWidth = 8.dp.roundToPx()
                            val adjustedX = when (h) {
                                0 -> 0
                                24 -> (totalPx - 16.dp.toPx()).roundToInt()
                                else -> xPx - halfWidth
                            }
                            IntOffset(adjustedX, yOffset.roundToPx())
                        }
                        .width(16.dp),
                    contentAlignment = when (h) {
                        0 -> Alignment.CenterStart
                        24 -> Alignment.CenterEnd
                        else -> Alignment.Center
                    }
                ) {
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (isNow) FontWeight.Bold else FontWeight.Medium,
                        color = when {
                            isNow -> colors.primary
                            isOdd -> colors.onSurfaceVariant.copy(alpha = 0.75f)
                            else -> colors.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun WeekCard(
    presetByWeekday: Map<Int, Map<Int, String>>,
    todayWeekday: Int,
    nowMin: Int?
) {
    val colors = LocalSvitloColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainerLow)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Тиждень",
                color = colors.onSurface,
                fontSize = 22.sp,
                lineHeight = 28.sp
            )
            Text(
                text = "можливі відключення",
                color = colors.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (d in 1..7) {
                val isToday = d == todayWeekday
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(24.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isToday) colors.secondaryContainer else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ScheduleMath.DAYS_MINI[d - 1],
                            color = if (isToday) colors.onSecondaryContainer else colors.onSurfaceVariant,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    TimelineStrip(
                        halves = ScheduleMath.toHalves(presetByWeekday[d]),
                        nowMin = if (isToday) nowMin else null,
                        height = 20.dp,
                        cornerRadius = 8.dp,
                        showLabels = false,
                        showDuration = false,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Box(modifier = Modifier.padding(start = 48.dp)) {
                HourAxis(nowMin = null)
            }
        }
    }
}

@Composable
fun SourcesSection(
    mirror: MirrorUiState,
    onRefresh: () -> Unit,
    onOpenDtek: () -> Unit
) {
    val colors = LocalSvitloColors.current
    val mirrorClock = ScheduleMath.fmtClock(mirror.lastUpdatedMs)
    val checkedAt = if (mirror.checkedAtMs > 0L) ScheduleMath.fmtClock(mirror.checkedAtMs) else ""
    val checkedSuffix = if (checkedAt.isNotEmpty()) " · перевірено о $checkedAt" else ""

    val (directIcon, directTint, directText) = when (mirror.directStatus) {
        MirrorStatus.LOADING -> Triple(SvitloPaths.SYNC, colors.onSurfaceVariant, "Оновлення напряму…")
        MirrorStatus.OK -> Triple(
            SvitloPaths.CLOUD_DONE,
            colors.success,
            if (checkedAt.isNotEmpty()) "Прямі дані · перевірено о $checkedAt" else "Прямі дані отримано"
        )
        MirrorStatus.ERROR -> Triple(
            SvitloPaths.CLOUD_OFF,
            colors.warning,
            mirror.directMessage.ifBlank { "Тимчасово недоступно · використовується резерв" }
        )
        else -> Triple(SvitloPaths.CLOUD_OFF, colors.onSurfaceVariant, "Натисніть, щоб оновити напряму")
    }

    val (iconPath, iconTint, statusText) = when (mirror.status) {
        MirrorStatus.LOADING -> Triple(SvitloPaths.SYNC, colors.onSurfaceVariant, "Оновлення…")
        MirrorStatus.OK -> Triple(SvitloPaths.CLOUD_DONE, colors.success, "Дзеркало оновлено о $mirrorClock$checkedSuffix")
        MirrorStatus.STALE -> Triple(SvitloPaths.HISTORY, colors.warning, "Дзеркало давно не оновлювалося ($mirrorClock)")
        MirrorStatus.ERROR -> Triple(SvitloPaths.CLOUD_OFF, colors.error, mirror.message.ifBlank { "Помилка" })
        MirrorStatus.IDLE -> Triple(SvitloPaths.CLOUD_OFF, colors.onSurfaceVariant, "Ще не перевірялося")
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "Джерела даних",
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                .background(colors.surfaceContainer)
                .clickable(onClick = onRefresh)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SymbolIcon(pathData = directIcon, tint = directTint, size = 24.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "ДТЕК / YASNO напряму", color = colors.onSurface, fontSize = 16.sp, lineHeight = 24.sp)
                Text(text = directText, color = colors.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp)
            }
            SymbolIcon(pathData = SvitloPaths.REFRESH, tint = colors.onSurfaceVariant, size = 22.dp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(colors.surfaceContainer)
                .clickable(onClick = onRefresh)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SymbolIcon(pathData = iconPath, tint = iconTint, size = 24.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Резерв: GitHub", color = colors.onSurface, fontSize = 16.sp, lineHeight = 24.sp)
                Text(text = statusText, color = colors.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                .background(colors.surfaceContainer)
                .clickable(onClick = onOpenDtek)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SymbolIcon(pathData = SvitloPaths.LANGUAGE, tint = colors.onSurfaceVariant, size = 24.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Сайт ДТЕК Київ", color = colors.onSurface, fontSize = 16.sp, lineHeight = 24.sp)
                Text(
                    text = "Відкрити вебсторінку (необов’язково)",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
            SymbolIcon(pathData = SvitloPaths.OPEN_IN_BROWSER, tint = colors.onSurfaceVariant, size = 24.dp)
        }
    }
}

@Composable
fun ConnectedToggleRow(
    options: List<Pair<String, String>>,
    selectedValue: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSvitloColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { index, (value, label) ->
            val checked = value == selectedValue
            val shape = when {
                checked -> RoundedCornerShape(20.dp)
                options.size == 1 -> RoundedCornerShape(20.dp)
                index == 0 -> RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 8.dp, bottomEnd = 8.dp)
                index == options.lastIndex -> RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 20.dp, bottomEnd = 20.dp)
                else -> RoundedCornerShape(8.dp)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(shape)
                    .background(if (checked) colors.primary else colors.surfaceContainer)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (checked) colors.onPrimary else colors.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TopBarIconButton(
    iconPath: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        SymbolIcon(pathData = iconPath, tint = tint, size = 24.dp)
    }
}
