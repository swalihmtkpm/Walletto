package com.walletto.mt.core.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.domain.calculator.CategoryBreakdown
import com.walletto.mt.domain.calculator.DailySpendingPoint
import com.walletto.mt.domain.calculator.MonthlyChartPoint
import kotlin.math.max

@Composable
fun IncomeVsExpenseChart(
    points: List<MonthlyChartPoint>,
    modifier: Modifier = Modifier
) {
    var animTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(points) { animTarget = 1f }
    val animProgress by animateFloatAsState(
        targetValue = animTarget,
        animationSpec = tween(durationMillis = 550),
        label = "barAnim"
    )
    val gridColor = WallettoThemeTokens.colors.border
    val secondaryText = WallettoThemeTokens.colors.secondaryText
    val maxVal = max(
        100L,
        points.maxOfOrNull { max(it.incomePaise, it.expensePaise) } ?: 100L
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = WallettoColors.PrimaryGreen, label = "Income")
            LegendDot(color = WallettoColors.NegativeRed, label = "Expense")
        }
        Spacer(Modifier.height(14.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(165.dp)
        ) {
            val h = size.height
            val w = size.width
            // Horizontal gridlines
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(gridColor.copy(alpha = 0.55f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }
            if (points.isEmpty()) return@Canvas
            val slotW = w / points.size
            val barW = (slotW * 0.28f).coerceAtMost(20.dp.toPx())
            val gap = 4.dp.toPx()

            points.forEachIndexed { idx, pt ->
                val centerX = slotW * idx + slotW / 2f
                val incRatio = (pt.incomePaise.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * animProgress
                val expRatio = (pt.expensePaise.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * animProgress

                val incH = (h * 0.92f) * incRatio
                val expH = (h * 0.92f) * expRatio

                drawRoundRect(
                    color = WallettoColors.PrimaryGreen,
                    topLeft = Offset(centerX - barW - gap / 2f, h - incH),
                    size = Size(barW, incH.coerceAtLeast(if (pt.incomePaise > 0) 4.dp.toPx() else 0f)),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                drawRoundRect(
                    color = WallettoColors.NegativeRed,
                    topLeft = Offset(centerX + gap / 2f, h - expH),
                    size = Size(barW, expH.coerceAtLeast(if (pt.expensePaise > 0) 4.dp.toPx() else 0f)),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryText
                )
            }
        }
    }
}

@Composable
fun LineTrendChart(
    labels: List<String>,
    valuesPaise: List<Long>,
    lineColor: Color = WallettoColors.PrimaryGreen,
    modifier: Modifier = Modifier
) {
    val gridColor = WallettoThemeTokens.colors.border
    val secondaryText = WallettoThemeTokens.colors.secondaryText
    val maxVal = max(100L, valuesPaise.maxOrNull() ?: 100L)
    val minVal = minOf(0L, valuesPaise.minOrNull() ?: 0L)
    val span = (maxVal - minVal).coerceAtLeast(100L)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
        ) {
            val h = size.height
            val w = size.width
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(gridColor.copy(alpha = 0.5f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }
            if (valuesPaise.size < 2) return@Canvas
            val stepX = w / (valuesPaise.size - 1)
            val coords = valuesPaise.mapIndexed { idx, v ->
                val x = idx * stepX
                val norm = ((v - minVal).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val y = h - (norm * h * 0.85f) - h * 0.06f
                Offset(x, y)
            }

            val fillPath = Path().apply {
                moveTo(coords.first().x, h)
                coords.forEach { lineTo(it.x, it.y) }
                lineTo(coords.last().x, h)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(lineColor.copy(alpha = 0.30f), Color.Transparent)
                )
            )

            val strokePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]
                    val curr = coords[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }
            drawPath(
                path = strokePath,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            coords.forEach { pt ->
                drawCircle(color = lineColor, radius = 4.dp.toPx(), center = pt)
                drawCircle(color = Color.White, radius = 1.8.dp.toPx(), center = pt)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { l ->
                Text(l, style = MaterialTheme.typography.labelSmall, color = secondaryText)
            }
        }
    }
}

@Composable
fun WeeklySpendingChart(
    days: List<DailySpendingPoint>,
    modifier: Modifier = Modifier
) {
    val gridColor = WallettoThemeTokens.colors.border
    val secondaryText = WallettoThemeTokens.colors.secondaryText
    val maxVal = max(100L, days.maxOfOrNull { it.expensePaise } ?: 100L)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
        ) {
            val h = size.height
            val w = size.width
            for (i in 0..2) {
                val y = h * (i / 2f)
                drawLine(gridColor.copy(alpha = 0.45f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }
            if (days.isEmpty()) return@Canvas
            val slotW = w / days.size
            val barW = (slotW * 0.45f).coerceAtMost(22.dp.toPx())
            days.forEachIndexed { idx, d ->
                val ratio = (d.expensePaise.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barH = (h * 0.90f) * ratio
                val left = slotW * idx + (slotW - barW) / 2f
                drawRoundRect(
                    color = if (d.expensePaise > 0) WallettoColors.WarningAmber else gridColor,
                    topLeft = Offset(left, h - barH.coerceAtLeast(4.dp.toPx())),
                    size = Size(barW, barH.coerceAtLeast(4.dp.toPx())),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            days.forEach { d ->
                Text(d.label, style = MaterialTheme.typography.labelSmall, color = secondaryText)
            }
        }
    }
}

@Composable
fun CategoryDonutChart(
    items: List<CategoryBreakdown>,
    totalPaise: Long,
    hideBalances: Boolean,
    modifier: Modifier = Modifier
) {
    val emptyTrack = WallettoThemeTokens.colors.secondaryBackground
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(136.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(136.dp)) {
                val strokeWidth = 22.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                if (items.isEmpty() || totalPaise <= 0L) {
                    drawArc(
                        color = emptyTrack,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )
                } else {
                    var startAngle = -90f
                    items.forEach { item ->
                        val sweep = ((item.amountPaise.toFloat() / totalPaise.toFloat()) * 360f).coerceAtLeast(2f)
                        drawArc(
                            color = IconCatalog.colorFromHex(item.colorHex),
                            startAngle = startAngle,
                            sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )
                        startAngle += sweep
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Total",
                    style = MaterialTheme.typography.labelSmall,
                    color = WallettoThemeTokens.colors.secondaryText
                )
                AmountText(
                    amountPaise = totalPaise,
                    hidden = hideBalances,
                    compact = true,
                    fontSize = 13.sp
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (items.isEmpty()) {
                Text(
                    "No expenses in this period",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WallettoThemeTokens.colors.secondaryText
                )
            } else {
                items.take(5).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(IconCatalog.colorFromHex(item.colorHex))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = "${String.format("%.0f", item.sharePercent)}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = WallettoThemeTokens.colors.secondaryText
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = WallettoThemeTokens.colors.secondaryText
        )
    }
}
