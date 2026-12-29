package com.example.myapplication.walletora.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.domain.calculator.CategoryBreakdownItem
import com.example.myapplication.walletora.domain.calculator.DailyTrendPoint
import com.example.myapplication.walletora.domain.model.Money
import com.example.myapplication.walletora.ui.theme.WalletoraBrandColors
import com.example.myapplication.walletora.ui.theme.WalletoraMotion
import com.example.myapplication.walletora.ui.theme.WalletoraSpacing
import com.example.myapplication.walletora.ui.theme.WalletoraThemeTokens
import java.time.format.DateTimeFormatter
import kotlin.math.max

/**
 * Animated Donut Chart derived strictly from stored category breakdown records.
 */
@Composable
fun CategoryDonutChart(
    items: List<CategoryBreakdownItem>,
    currency: String,
    hideBalances: Boolean,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        WalletoraEmptyState(
            icon = Icons.Rounded.DonutLarge,
            title = "No category spending yet",
            description = "Record expenses during this date range to view category distribution.",
            modifier = modifier,
        )
        return
    }

    val total = items.sumOf { it.amountMinor }.coerceAtLeast(1L)
    val reducedMotion = WalletoraThemeTokens.reducedMotion
    val sweepScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(if (reducedMotion) 0 else WalletoraMotion.EMPHASIS_MS),
        label = "donut_sweep",
    )

    val sliceColors = items.take(6).mapIndexed { index, slice ->
        if (slice.colorHex != 0L) Color(slice.colorHex)
        else WalletoraBrandColors.ChartPalette[index % WalletoraBrandColors.ChartPalette.size]
    }
    val otherSliceColor = WalletoraThemeTokens.semantic.mutedText

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(172.dp)) {
                val strokeWidth = 28.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                var startAngle = -90f
                val topSlices = items.take(6)
                val otherMinor = items.drop(6).sumOf { it.amountMinor }

                topSlices.forEachIndexed { idx, slice ->
                    val sweep = (slice.amountMinor.toFloat() / total.toFloat()) * 360f * sweepScale
                    if (sweep > 0.5f) {
                        drawArc(
                            color = sliceColors[idx],
                            startAngle = startAngle,
                            sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                        )
                        startAngle += sweep
                    }
                }
                if (otherMinor > 0L) {
                    val sweep = (otherMinor.toFloat() / total.toFloat()) * 360f * sweepScale
                    drawArc(
                        color = otherSliceColor,
                        startAngle = startAngle,
                        sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = Money.formatCompact(total, currency, hideAmount = hideBalances),
                    style = WalletoraThemeTokens.numeric.balanceMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.take(6).forEachIndexed { idx, item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(sliceColors[idx]),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = item.categoryName,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${item.percentage.toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = Money.format(item.amountMinor, currency, hideAmount = hideBalances),
                        style = WalletoraThemeTokens.numeric.balanceSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/**
 * Grouped Bar Chart comparing Earned Income vs Recognized Expenses for the selected period.
 */
@Composable
fun IncomeVsExpenseBarChart(
    earnedIncomeMinor: Long,
    recognizedExpensesMinor: Long,
    currency: String,
    hideBalances: Boolean,
    modifier: Modifier = Modifier,
) {
    if (earnedIncomeMinor <= 0L && recognizedExpensesMinor <= 0L) {
        WalletoraEmptyState(
            icon = Icons.Rounded.BarChart,
            title = "No income or expense activity",
            description = "Recorded income and recognized expenses will compare side-by-side here.",
            modifier = modifier,
        )
        return
    }

    val semantic = WalletoraThemeTokens.semantic
    val maxVal = max(earnedIncomeMinor, recognizedExpensesMinor).coerceAtLeast(1L)
    val incFrac = (earnedIncomeMinor.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
    val expFrac = (recognizedExpensesMinor.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
        ) {
            val barWidth = (size.width * 0.22f).coerceIn(44.dp.toPx(), 76.dp.toPx())
            val maxH = size.height - 12.dp.toPx()
            val incH = (maxH * incFrac).coerceAtLeast(if (earnedIncomeMinor > 0L) 6.dp.toPx() else 0f)
            val expH = (maxH * expFrac).coerceAtLeast(if (recognizedExpensesMinor > 0L) 6.dp.toPx() else 0f)

            // Baseline
            drawLine(
                color = semantic.cardBorder,
                start = Offset(0f, size.height - 2.dp.toPx()),
                end = Offset(size.width, size.height - 2.dp.toPx()),
                strokeWidth = 1.5.dp.toPx(),
            )

            val center = size.width / 2f
            val gap = 24.dp.toPx()
            drawRoundRect(
                color = semantic.income,
                topLeft = Offset(center - gap / 2f - barWidth, size.height - 2.dp.toPx() - incH),
                size = Size(barWidth, incH),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
            )
            drawRoundRect(
                color = semantic.expense,
                topLeft = Offset(center + gap / 2f, size.height - 2.dp.toPx() - expH),
                size = Size(barWidth, expH),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Earned Income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    Money.format(earnedIncomeMinor, currency, hideAmount = hideBalances),
                    style = WalletoraThemeTokens.numeric.balanceSmall,
                    color = semantic.income,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Recognized Expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    Money.format(recognizedExpensesMinor, currency, hideAmount = hideBalances),
                    style = WalletoraThemeTokens.numeric.balanceSmall,
                    color = semantic.expense,
                )
            }
        }
    }
}

/**
 * Line Chart showing either daily recognized spending trend OR daily closing liquid account balance trend.
 */
@Composable
fun FinancialTrendLineChart(
    points: List<DailyTrendPoint>,
    showBalanceTrend: Boolean,
    currency: String,
    hideBalances: Boolean,
    modifier: Modifier = Modifier,
) {
    val values = points.map { if (showBalanceTrend) it.closingLiquidBalanceMinor else it.expenseMinor }
    if (points.isEmpty() || (!showBalanceTrend && values.all { it == 0L })) {
        WalletoraEmptyState(
            icon = Icons.AutoMirrored.Rounded.ShowChart,
            title = if (showBalanceTrend) "No balance trend data" else "No spending trend yet",
            description = "Transactions recorded in this date range will plot automatically here.",
            modifier = modifier,
        )
        return
    }

    val semantic = WalletoraThemeTokens.semantic
    val lineColor = if (showBalanceTrend) MaterialTheme.colorScheme.primary else semantic.expense
    val minVal = values.minOrNull() ?: 0L
    val maxVal = values.maxOrNull() ?: 1L
    val span = (maxVal - minVal).coerceAtLeast(1L)
    val dateFmt = DateTimeFormatter.ofPattern("dd MMM")

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Peak: ${Money.formatCompact(maxVal, currency, hideAmount = hideBalances)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Low: ${Money.formatCompact(minVal, currency, hideAmount = hideBalances)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            val padTop = 12.dp.toPx()
            val padBottom = 12.dp.toPx()
            val drawH = (size.height - padTop - padBottom).coerceAtLeast(10f)
            val stepX = if (points.size <= 1) 0f else size.width / (points.size - 1).toFloat()

            // Subtle horizontal guide lines
            for (i in 0..2) {
                val y = padTop + (drawH * i / 2f)
                drawLine(
                    color = semantic.cardBorder.copy(alpha = 0.6f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val coords = values.mapIndexed { idx, v ->
                val x = if (points.size <= 1) size.width / 2f else idx * stepX
                val norm = ((v - minVal).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val y = padTop + drawH * (1f - norm)
                Offset(x, y)
            }

            if (coords.size >= 2) {
                val fillPath = Path().apply {
                    moveTo(coords.first().x, size.height - padBottom)
                    coords.forEach { lineTo(it.x, it.y) }
                    lineTo(coords.last().x, size.height - padBottom)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.22f), Color.Transparent),
                        startY = padTop,
                        endY = size.height - padBottom,
                    ),
                )

                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    coords.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            if (coords.size <= 31) {
                coords.forEach { pt ->
                    drawCircle(color = lineColor, radius = 3.dp.toPx(), center = pt)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = points.first().date.format(dateFmt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (points.size > 2) {
                Text(
                    text = points[points.size / 2].date.format(dateFmt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = points.last().date.format(dateFmt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
