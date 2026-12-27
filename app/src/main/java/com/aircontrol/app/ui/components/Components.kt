package com.aircontrol.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aircontrol.app.model.AnalyzerSnapshot
import com.aircontrol.app.model.EQ_MAX_DB
import com.aircontrol.app.model.EQ_MIN_DB
import com.aircontrol.app.ui.theme.AirColors
import kotlin.math.abs

@Composable
fun StudioPanel(
    modifier: Modifier = Modifier,
    containerColor: Color = AirColors.Card,
    borderColor: Color = AirColors.Border,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun MiniBadge(
    text: String,
    color: Color = AirColors.Accent,
    backgroundColor: Color = color.copy(alpha = 0.14f),
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(backgroundColor)
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
fun AirControlSlider(
    title: String,
    value: Float,
    valueText: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    minLabel: String = "",
    maxLabel: String = "",
    enabled: Boolean = true,
    onReset: (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = if (enabled) AirColors.TextPrimary else AirColors.TextMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueText,
                color = if (enabled) AirColors.Accent else AirColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AirColors.Accent.copy(alpha = if (enabled) 0.12f else 0.05f))
                    .then(if (onReset != null && enabled) Modifier.clickable { onReset() } else Modifier)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = AirColors.Cyan,
                activeTrackColor = AirColors.Accent,
                inactiveTrackColor = AirColors.Border,
                disabledThumbColor = AirColors.TextMuted,
                disabledActiveTrackColor = AirColors.Border
            )
        )
        if (minLabel.isNotEmpty() || maxLabel.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(minLabel, color = AirColors.TextMuted, fontSize = 10.sp)
                Text(maxLabel, color = AirColors.TextMuted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun SpectrumVisualizer(
    spectrum: FloatArray,
    modifier: Modifier = Modifier,
    barColorBottom: Color = AirColors.AccentDeep,
    barColorTop: Color = AirColors.Cyan,
    showIdleBaseline: Boolean = true
) {
    Canvas(modifier = modifier) {
        val count = spectrum.size
        if (count == 0) return@Canvas
        val gap = 4.dp.toPx()
        val totalGap = gap * (count - 1)
        val barWidth = ((size.width - totalGap) / count).coerceAtLeast(2f)
        val maxHeight = size.height
        val brush = Brush.verticalGradient(
            colors = listOf(barColorTop, AirColors.Accent, barColorBottom),
            startY = 0f,
            endY = maxHeight
        )

        for (i in 0 until count) {
            val raw = spectrum[i].coerceIn(0f, 1f)
            val display = if (showIdleBaseline) raw.coerceAtLeast(0.06f) else raw
            val barHeight = (display * maxHeight).coerceAtLeast(2.dp.toPx())
            val x = i * (barWidth + gap)
            val y = maxHeight - barHeight
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                alpha = if (raw > 0.04f) 0.95f else 0.35f
            )
            if (raw > 0.12f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.65f),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, 2.dp.toPx()),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}

@Composable
fun StereoLevelMeter(
    analyzer: AnalyzerSnapshot,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SingleChannelMeter("L", analyzer.rmsLeft, analyzer.peakLeft)
            SingleChannelMeter("R", analyzer.rmsRight, analyzer.peakRight)
        }
        MiniBadge(
            text = if (analyzer.limiterActive) "LIM" else "OK",
            color = if (analyzer.limiterActive) AirColors.Amber else AirColors.Mint,
            modifier = Modifier.width(44.dp)
        )
    }
}

@Composable
private fun SingleChannelMeter(label: String, rms: Float, peak: Float) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, color = AirColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(AirColors.SurfaceDark)
        ) {
            val w = size.width
            val h = size.height
            val rmsW = (rms.coerceIn(0f, 1f) * w)
            val peakX = (peak.coerceIn(0f, 1f) * w).coerceAtMost(w - 2.dp.toPx())
            val grad = Brush.horizontalGradient(
                0f to AirColors.Mint,
                0.70f to AirColors.Cyan,
                0.90f to AirColors.Amber,
                1f to AirColors.Rose
            )
            if (rmsW > 0f) {
                drawRoundRect(
                    brush = grad,
                    size = Size(rmsW, h),
                    cornerRadius = CornerRadius(h / 2f, h / 2f)
                )
            }
            if (peak > 0.04f) {
                drawRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(peakX, 0f),
                    size = Size(2.dp.toPx(), h)
                )
            }
        }
    }
}

@Composable
fun EqResponseCurve(
    curveDb: FloatArray,
    spectrum: FloatArray,
    dspEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AirColors.SurfaceDark)
            .border(1.dp, AirColors.BorderSoft, RoundedCornerShape(16.dp))
    ) {
        val w = size.width
        val h = size.height
        val padV = 14.dp.toPx()
        val usableH = h - padV * 2
        val midY = h / 2f

        // Background live spectrum hint
        if (spectrum.isNotEmpty()) {
            val barCount = spectrum.size
            val barW = w / barCount
            for (i in 0 until barCount) {
                val bh = spectrum[i].coerceIn(0f, 1f) * (h * 0.78f)
                drawRect(
                    color = (if (dspEnabled) AirColors.Accent else AirColors.TextMuted).copy(alpha = 0.11f),
                    topLeft = Offset(i * barW + 1f, h - bh),
                    size = Size((barW - 2f).coerceAtLeast(1f), bh)
                )
            }
        }

        // Horizontal dB guide lines (+6, 0, -6)
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        listOf(-6f, 0f, 6f).forEach { db ->
            val y = midY - (db / 15f) * (usableH / 2f)
            drawLine(
                color = if (db == 0f) AirColors.Border else AirColors.BorderSoft,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (db == 0f) 1.5f else 1f,
                pathEffect = if (db == 0f) null else dash
            )
        }

        if (curveDb.size < 2) return@Canvas
        val path = Path()
        val fillPath = Path()
        val stepX = w / (curveDb.size - 1)

        curveDb.forEachIndexed { idx, db ->
            val clamped = db.coerceIn(-15f, 15f)
            val x = idx * stepX
            val y = midY - (clamped / 15f) * (usableH / 2f)
            if (idx == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, midY)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, midY)
        fillPath.close()

        val curveColor = if (dspEnabled) AirColors.Cyan else AirColors.TextMuted
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(curveColor.copy(alpha = 0.25f), curveColor.copy(alpha = 0.02f))
            )
        )
        drawPath(
            path = path,
            color = curveColor,
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Custom touch-friendly studio vertical EQ fader with tap-to-set, drag, and double-tap-to-zero.
 */
@Composable
fun VerticalEqFader(
    label: String,
    dbValue: Float,
    enabled: Boolean,
    onDbChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnChange by rememberUpdatedState(onDbChange)
    val currentEnabled by rememberUpdatedState(enabled)

    val norm = ((dbValue - EQ_MIN_DB) / (EQ_MAX_DB - EQ_MIN_DB)).coerceIn(0f, 1f)
    val dbLabel = when {
        abs(dbValue) < 0.2f -> "0"
        dbValue > 0f -> "+${dbValue.toInt()}"
        else -> "${dbValue.toInt()}"
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = dbLabel,
            color = when {
                !enabled -> AirColors.TextMuted
                abs(dbValue) >= 0.2f -> AirColors.Cyan
                else -> AirColors.TextMuted
            },
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.clickable(enabled = enabled) { onDbChange(0f) }
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(148.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { if (currentEnabled) currentOnChange(0f) },
                        onTap = { offset ->
                            if (!currentEnabled) return@detectTapGestures
                            val pad = 10.dp.toPx()
                            val usable = (size.height - pad * 2).coerceAtLeast(1f)
                            val frac = (1f - ((offset.y - pad) / usable)).coerceIn(0f, 1f)
                            currentOnChange(EQ_MIN_DB + frac * (EQ_MAX_DB - EQ_MIN_DB))
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ ->
                        if (!currentEnabled) return@detectVerticalDragGestures
                        change.consume()
                        val pad = 10.dp.toPx()
                        val usable = (size.height - pad * 2).coerceAtLeast(1f)
                        val frac = (1f - ((change.position.y - pad) / usable)).coerceIn(0f, 1f)
                        currentOnChange(EQ_MIN_DB + frac * (EQ_MAX_DB - EQ_MIN_DB))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pad = 10.dp.toPx()
                val usable = (size.height - pad * 2).coerceAtLeast(1f)
                val cx = size.width / 2f
                val midY = pad + usable / 2f
                val thumbY = pad + (1f - norm) * usable
                val trackW = 5.dp.toPx()

                // Inactive rail
                drawRoundRect(
                    color = AirColors.SurfaceDark,
                    topLeft = Offset(cx - trackW / 2f, pad),
                    size = Size(trackW, usable),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )
                // Center tick
                drawLine(
                    color = AirColors.Border,
                    start = Offset(cx - 8.dp.toPx(), midY),
                    end = Offset(cx + 8.dp.toPx(), midY),
                    strokeWidth = 1.dp.toPx()
                )
                // Active fill from 0 dB center to thumb
                val top = minOf(midY, thumbY)
                val segH = abs(thumbY - midY)
                if (segH > 1f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (enabled) listOf(AirColors.Cyan, AirColors.AccentDeep)
                            else listOf(AirColors.TextMuted, AirColors.TextMuted)
                        ),
                        topLeft = Offset(cx - trackW / 2f, top),
                        size = Size(trackW, segH),
                        cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                    )
                }
                // Thumb glow
                if (enabled) {
                    drawCircle(
                        color = AirColors.Cyan.copy(alpha = 0.22f),
                        radius = 12.dp.toPx(),
                        center = Offset(cx, thumbY)
                    )
                }
                drawCircle(
                    color = if (enabled) AirColors.TextPrimary else AirColors.TextMuted,
                    radius = 7.dp.toPx(),
                    center = Offset(cx, thumbY)
                )
                drawCircle(
                    color = if (enabled) AirColors.AccentDeep else AirColors.Border,
                    radius = 3.dp.toPx(),
                    center = Offset(cx, thumbY)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = AirColors.TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun AutoPanOrbitIndicator(
    panPosition: Float,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AirColors.SurfaceDark)
            .border(1.dp, AirColors.BorderSoft, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("L", color = AirColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
        ) {
            val midY = size.height / 2f
            drawLine(
                color = AirColors.Border,
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Center tick
            drawCircle(
                color = AirColors.Border,
                radius = 3.dp.toPx(),
                center = Offset(size.width / 2f, midY)
            )
            val norm = ((panPosition.coerceIn(-1f, 1f)) + 1f) * 0.5f
            val dotX = norm * size.width
            if (active) {
                drawCircle(
                    color = AirColors.Cyan.copy(alpha = 0.28f),
                    radius = 10.dp.toPx(),
                    center = Offset(dotX, midY)
                )
            }
            drawCircle(
                color = if (active) AirColors.Cyan else AirColors.TextMuted,
                radius = 5.5.dp.toPx(),
                center = Offset(dotX, midY)
            )
        }
        Text("R", color = AirColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun StatusDot(color: Color, size: Dp = 8.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}
