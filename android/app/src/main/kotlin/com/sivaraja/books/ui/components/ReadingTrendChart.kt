package com.sivaraja.books.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sivaraja.books.ui.theme.AppColors
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun ReadingTrendChart(dailyData: Map<String, Int>) {
    val ranges = listOf(
        "1D", "3D", "5D", "7D", "14D", "30D",
        "3M", "5M", "7M", "1Y", "2Y", "3Y", "5Y", "10Y", "ALL"
    )
    var selectedRange by remember { mutableStateOf("7D") }

    val maxAvailableDays = remember(dailyData) {
        val today = LocalDate.now()
        val minDate = dailyData.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .minOrNull() ?: today
        (ChronoUnit.DAYS.between(minDate, today).toInt() + 1).coerceAtLeast(7)
    }

    val requestedDays = when {
        selectedRange.endsWith("D") -> selectedRange.dropLast(1).toIntOrNull() ?: 7
        selectedRange == "3M" -> 90
        selectedRange == "5M" -> 150
        selectedRange == "7M" -> 210
        selectedRange == "1Y" -> 365
        selectedRange == "2Y" -> 730
        selectedRange == "3Y" -> 1095
        selectedRange == "5Y" -> 1825
        selectedRange == "10Y" -> 3650
        else -> maxAvailableDays
    }

    val isClamped = requestedDays > maxAvailableDays && selectedRange != "ALL"
    val days = if (isClamped) maxAvailableDays else requestedDays

    val points = remember(dailyData, days) {
        val today = LocalDate.now()
        (days - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val secs = dailyData[date.toString()] ?: 0
            secs / 60f
        }
    }

    val maxY = remember(points) {
        ((points.maxOrNull() ?: 0f).coerceAtLeast(10f)) * 1.2f
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Surface2)
            .padding(16.dp)
    ) {
        Text(
            text = "Reading Trend (Minutes/Day)",
            color = AppColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ranges.forEach { range ->
                val isSelected = range == selectedRange
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isSelected) AppColors.Primary else AppColors.Surface3)
                        .clickable { selectedRange = range }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = range,
                        color = if (isSelected) Color.White else AppColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        if (isClamped) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Showing all available data since you started.",
                color = AppColors.Orange,
                fontSize = 11.sp,
                fontStyle = FontStyle.Italic
            )
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Y-axis labels
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${maxY.toInt()}m", color = AppColors.TextMuted, fontSize = 10.sp)
                Text("${(maxY / 2).toInt()}m", color = AppColors.TextMuted, fontSize = 10.sp)
                Text("0m", color = AppColors.TextMuted, fontSize = 10.sp)
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                if (points.isEmpty()) return@Canvas
                val w = size.width
                val h = size.height

                // Horizontal grid lines
                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = h * frac
                    drawLine(
                        color = AppColors.Border,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val stepX = if (points.size > 1) w / (points.size - 1) else w
                val linePath = Path()
                val fillPath = Path()

                points.forEachIndexed { idx, value ->
                    val x = idx * stepX
                    val y = h - (value / maxY).coerceIn(0f, 1f) * h
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    if (idx == points.lastIndex) {
                        fillPath.lineTo(x, h)
                        fillPath.close()
                    }
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(
                            AppColors.Heatmap4.copy(alpha = 0.25f),
                            Color.Transparent
                        )
                    )
                )
                drawPath(
                    path = linePath,
                    color = AppColors.Heatmap4,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}
