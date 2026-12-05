package com.example.caldavcalendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Собственный мини-календарь вместо Material3 DatePicker: у стандартного виджета
 * фиксированная минимальная ширина ~360dp, и на узких экранах седьмая колонка
 * («Вс») обрезалась. Здесь 7 колонок делятся по weight, поэтому влезают всегда.
 *
 * onConfirm отдаёт локальную полночь выбранной даты (epoch ms).
 */
@Composable
fun MiniDatePickerDialog(
    title: String = "Выберите дату",
    initialMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initial = remember { Calendar.getInstance().apply { timeInMillis = initialMillis } }
    var viewYear by remember { mutableIntStateOf(initial.get(Calendar.YEAR)) }
    var viewMonth by remember { mutableIntStateOf(initial.get(Calendar.MONTH)) }
    var selectedY by remember { mutableIntStateOf(initial.get(Calendar.YEAR)) }
    var selectedM by remember { mutableIntStateOf(initial.get(Calendar.MONTH)) }
    var selectedD by remember { mutableIntStateOf(initial.get(Calendar.DAY_OF_MONTH)) }

    val today = remember { Calendar.getInstance() }
    val monthTitle = remember(viewYear, viewMonth) {
        val first = Calendar.getInstance().apply {
            clear()
            set(viewYear, viewMonth, 1, 0, 0, 0)
        }
        SimpleDateFormat("MMMM yyyy", Locale("ru"))
            .format(first.time)
            .replaceFirstChar { it.uppercase() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 4.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (--viewMonth < 0) {
                            viewMonth = 11
                            viewYear--
                        }
                    }) { Text("‹", fontSize = 20.sp) }
                    Text(
                        text = monthTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        if (++viewMonth > 11) {
                            viewMonth = 0
                            viewYear++
                        }
                    }) { Text("›", fontSize = 20.sp) }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { label ->
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.outline,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                val cells = remember(viewYear, viewMonth) { buildDateCells(viewYear, viewMonth) }
                for (row in 0 until 6) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (col in 0 until 7) {
                            val cell = cells[row * 7 + col]
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(1.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (cell != null) {
                                    val isSelected = cell.year == selectedY &&
                                        cell.month == selectedM &&
                                        cell.day == selectedD
                                    val isToday = cell.year == today.get(Calendar.YEAR) &&
                                        cell.month == today.get(Calendar.MONTH) &&
                                        cell.day == today.get(Calendar.DAY_OF_MONTH)
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else Color.Transparent
                                            )
                                            .clickable {
                                                selectedY = cell.year
                                                selectedM = cell.month
                                                selectedD = cell.day
                                                viewYear = cell.year
                                                viewMonth = cell.month
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = cell.day.toString(),
                                            fontSize = 13.sp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else if (isToday) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            fontWeight = if (isToday || isSelected) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Отмена") }
                    TextButton(onClick = {
                        val picked = Calendar.getInstance()
                        picked.clear()
                        picked.set(selectedY, selectedM, selectedD, 0, 0, 0)
                        onConfirm(picked.timeInMillis)
                    }) { Text("ОК") }
                }
            }
        }
    }
}

data class DateCell(val year: Int, val month: Int, val day: Int)

/** 42 ячейки месяца: null — пустое место до первого числа. */
fun buildDateCells(year: Int, month: Int): List<DateCell?> {
    val first = Calendar.getInstance().apply {
        clear()
        set(year, month, 1, 0, 0, 0)
    }
    val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7 // понедельник = 0
    val daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH)
    val cells = mutableListOf<DateCell?>()
    repeat(offset) { cells.add(null) }
    for (d in 1..daysInMonth) cells.add(DateCell(year, month, d))
    while (cells.size < 42) cells.add(null)
    return cells
}