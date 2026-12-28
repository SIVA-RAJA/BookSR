package com.sivaraja.books.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sivaraja.books.ui.theme.AppColors
import java.time.LocalDate

@Composable
fun ReadingHeatmap(dailyData: Map<String, Int>) {
    val currentYear = LocalDate.now().year
    var selectedYear by remember { mutableIntStateOf(currentYear) }
    var selectedTooltip by remember { mutableStateOf<String?>(null) }

    val minYear = remember(dailyData) {
        dailyData.keys.mapNotNull { it.take(4).toIntOrNull() }.minOrNull() ?: currentYear
    }

    val columns = remember(selectedYear) { buildWeekColumns(selectedYear) }
    val monthCenters = remember(columns) { buildMonthCenters(columns) }

    fun colorFor(seconds: Int?): Color {
        if (seconds == null || seconds == 0) return AppColors.Heatmap0
        return when {
            seconds < 5 * 60 -> AppColors.Heatmap1
            seconds < 15 * 60 -> AppColors.Heatmap2
            seconds < 30 * 60 -> AppColors.Heatmap3
            else -> AppColors.Heatmap4
        }
    }

    fun formatDuration(seconds: Int?): String {
        if (seconds == null || seconds == 0) return "No reading"
        if (seconds < 60) return "${seconds}s read"
        val m = seconds / 60
        return if (m < 60) "${m}m read" else "${m / 60}h ${m % 60}m read"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Surface2)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Reading Activity",
                color = AppColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { if (selectedYear > minYear) selectedYear-- },
                    enabled = selectedYear > minYear,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Rounded.ChevronLeft,
                        null,
                        tint = if (selectedYear > minYear) AppColors.TextPrimary else AppColors.TextMuted
                    )
                }
                Text(
                    text = selectedYear.toString(),
                    color = AppColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = { if (selectedYear < currentYear) selectedYear++ },
                    enabled = selectedYear < currentYear,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        null,
                        tint = if (selectedYear < currentYear) AppColors.TextPrimary else AppColors.TextMuted
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        val cellSize = 12.dp
        val cellGap = 3.dp
        val colStep = cellSize + cellGap // 15.dp per week column

        Row(modifier = Modifier.fillMaxWidth()) {
            // Day labels column
            Column(
                modifier = Modifier.padding(top = 18.dp, end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(cellGap)
            ) {
                val days = listOf("S", "M", "T", "W", "T", "F", "S")
                days.forEachIndexed { idx, label ->
                    Box(modifier = Modifier.height(cellSize), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (idx % 2 == 1) label else "",
                            color = AppColors.TextMuted,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            // Scrollable week columns with independently positioned month labels
            val scrollState = rememberScrollState(Int.MAX_VALUE)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState)
            ) {
                // Month label row centered over each month's cells
                val labelBoxWidth = 36.dp
                val totalGridWidth = colStep * columns.size + 12.dp
                Box(
                    modifier = Modifier
                        .width(totalGridWidth)
                        .height(18.dp)
                ) {
                    monthCenters.forEach { (avgCol, label) ->
                        val centerX = colStep * avgCol + cellSize / 2
                        val offsetX = (centerX - labelBoxWidth / 2).coerceAtLeast(0.dp)
                        Box(
                            modifier = Modifier
                                .offset(x = offsetX)
                                .width(labelBoxWidth),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = AppColors.TextMuted,
                                fontSize = 9.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Visible
                            )
                        }
                    }
                }

                // Grid cells drawn in a single Canvas for smooth 120Hz scrolling
                val density = LocalDensity.current
                val cellSizePx = with(density) { cellSize.toPx() }
                val cellGapPx = with(density) { cellGap.toPx() }
                val colStepPx = cellSizePx + cellGapPx
                val gridWidth = colStep * columns.size
                val gridHeight = cellSize * 7 + cellGap * 6

                Canvas(
                    modifier = Modifier
                        .width(gridWidth)
                        .height(gridHeight)
                        .pointerInput(columns, dailyData) {
                            detectTapGestures { pos ->
                                val colIdx = (pos.x / colStepPx).toInt()
                                val rowIdx = (pos.y / colStepPx).toInt()
                                val week = columns.getOrNull(colIdx) ?: return@detectTapGestures
                                val day = week.getOrNull(rowIdx) ?: return@detectTapGestures
                                val key = day.toString()
                                val secs = dailyData[key]
                                selectedTooltip = "$key • ${formatDuration(secs)}"
                            }
                        }
                ) {
                    val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    val sz = Size(cellSizePx, cellSizePx)
                    columns.forEachIndexed { colIdx, week ->
                        val x = colIdx * colStepPx
                        week.forEachIndexed { rowIdx, day ->
                            if (day != null) {
                                val y = rowIdx * colStepPx
                                val secs = dailyData[day.toString()]
                                drawRoundRect(
                                    color = colorFor(secs),
                                    topLeft = Offset(x, y),
                                    size = sz,
                                    cornerRadius = corner
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedTooltip != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = selectedTooltip!!,
                color = AppColors.TextSecondary,
                fontSize = 11.sp
            )
        }
    }
}

private fun buildWeekColumns(year: Int): List<List<LocalDate?>> {
    val jan1 = LocalDate.of(year, 1, 1)
    val daysToSunday = jan1.dayOfWeek.value % 7
    var cur = jan1.minusDays(daysToSunday.toLong())
    val today = LocalDate.now()
    val lastDay = if (year < today.year) LocalDate.of(year, 12, 31) else today

    val columns = mutableListOf<List<LocalDate?>>()
    while (!cur.isAfter(lastDay)) {
        val week = (0 until 7).map { d ->
            val day = cur.plusDays(d.toLong())
            if (day.year == year && !day.isAfter(lastDay)) day else null
        }
        columns.add(week)
        cur = cur.plusDays(7)
    }
    return columns
}

private fun buildMonthCenters(columns: List<List<LocalDate?>>): List<Pair<Float, String>> {
    val abbr = listOf("", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val colSumByMonth = IntArray(13)
    val dayCountByMonth = IntArray(13)

    columns.forEachIndexed { colIdx, week ->
        for (day in week) {
            if (day != null) {
                val m = day.monthValue
                colSumByMonth[m] += colIdx
                dayCountByMonth[m] += 1
            }
        }
    }

    val centers = mutableListOf<Pair<Float, String>>()
    for (m in 1..12) {
        val count = dayCountByMonth[m]
        if (count > 0) {
            val avgCol = colSumByMonth[m].toFloat() / count.toFloat()
            centers.add(avgCol to abbr[m])
        }
    }
    return centers
}
