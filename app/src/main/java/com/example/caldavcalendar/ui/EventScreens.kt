package com.example.caldavcalendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.caldavcalendar.caldav.CalDavParser
import com.example.caldavcalendar.model.EventEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun EventDetailScreen(
    eventId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    vm: AppViewModel = viewModel()
) {
    val event by vm.eventOf(eventId).collectAsState(initial = null)
    var confirmDelete by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = "Событие",
        onBack = onBack,
        actions = {
            event?.let { e ->
                IconButton(onClick = { onEdit(e.id) }) {
                    Icon(Icons.Default.Edit, contentDescription = "Изменить")
                }
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Удалить",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    ) {
        val e = event
        if (e == null) {
            EmptyState(
                icon = Icons.Default.Edit,
                title = "Событие не найдено",
                text = "Возможно, оно было удалено"
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(e.color))
                )

                Text(
                    text = e.summary.ifEmpty { "(без названия)" },
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                LabeledRow("Начало", formatDateTime(e.startTime))
                LabeledRow("Конец", formatDateTime(e.endTime))
                if (e.isAllDay) LabeledRow("Тип", "весь день")
                if (e.location.isNotEmpty()) LabeledRow("Место", e.location)
                if (e.rrule.isNotEmpty()) LabeledRow("Повторение", describeRule(e.rrule))
                LabeledRow("Статус", e.status)
                if (e.isDeleted) LabeledRow("Состояние", "удалено (ожидает синхронизации)")
                if (e.dirty) LabeledRow("Состояние", "есть локальные изменения")

                if (e.description.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    Text("Описание", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(e.description, fontSize = 14.sp)
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить событие?") },
            text = { Text("Событие будет удалено и на сервере при следующей синхронизации.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteEvent(eventId)
                    confirmDelete = false
                    onBack()
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
fun EventEditScreen(
    eventId: String?,
    calendarId: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    vm: AppViewModel = viewModel()
) {
    val existing by if (eventId != null) {
        vm.eventOf(eventId).collectAsState(initial = null)
    } else {
        remember { mutableStateOf<EventEntity?>(null) }
    }

    var summary by remember(existing) { mutableStateOf(existing?.summary.orEmpty()) }
    var description by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var location by remember(existing) { mutableStateOf(existing?.location.orEmpty()) }
    var startMillis by remember(existing) {
        mutableStateOf(existing?.startTime ?: System.currentTimeMillis())
    }
    var endMillis by remember(existing) {
        mutableStateOf(existing?.endTime ?: (System.currentTimeMillis() + 3_600_000L))
    }
    var editingField by remember { mutableStateOf<String?>(null) }
    var allDay by remember(existing) { mutableStateOf(existing?.isAllDay ?: false) }
    var color by remember(existing) { mutableStateOf(existing?.color ?: 0xFF2196F3.toInt()) }

    val palette = remember {
        listOf(
            0xFF1976D2.toInt(), 0xFF4CAF50.toInt(), 0xFFF44336.toInt(),
            0xFFFF9800.toInt(), 0xFF9C27B0.toInt(), 0xFF009688.toInt(),
            0xFFE91E63.toInt(), 0xFF3F51B5.toInt()
        )
    }

    ScreenScaffold(
        title = if (eventId == null) "Новое событие" else "Редактирование",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = summary,
                onValueChange = { summary = it },
                label = { Text("Название") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Место") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = allDay, onCheckedChange = { allDay = it })
                Text("Весь день", fontSize = 15.sp)
            }

            PickerRow(
                label = "Начало, дата",
                value = SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(Date(startMillis)),
                onClick = { editingField = "startDate" }
            )

            if (!allDay) {
                PickerRow(
                    label = "Начало, время",
                    value = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(startMillis)),
                    onClick = { editingField = "startTime" }
                )
            }

            PickerRow(
                label = "Конец, дата",
                value = SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(Date(endMillis)),
                onClick = { editingField = "endDate" }
            )

            if (!allDay) {
                PickerRow(
                    label = "Конец, время",
                    value = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(endMillis)),
                    onClick = { editingField = "endTime" }
                )
            }

            Text("Цвет", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                palette.forEach { c ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(
                                width = if (c == color) 3.dp else 1.dp,
                                color = if (c == color) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                },
                                shape = CircleShape
                            )
                            .clickable { color = c }
                    )
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Описание") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val start = if (allDay) startOfDay(startMillis) else startMillis
                    val end = if (allDay) {
                        val c = Calendar.getInstance().apply { timeInMillis = startOfDay(startMillis) }
                        c.add(Calendar.DAY_OF_MONTH, 1)
                        c.timeInMillis
                    } else {
                        endMillis
                    }
                    val targetCalendar = calendarId
                        ?: existing?.calendarId
                        ?: ""
                    val event = EventEntity(
                        id = existing?.id ?: UUID.randomUUID().toString(),
                        calendarId = targetCalendar,
                        accountId = existing?.accountId.orEmpty(),
                        uid = existing?.uid ?: CalDavParser.newUid(),
                        etag = existing?.etag.orEmpty(),
                        summary = summary.trim(),
                        description = description.trim(),
                        location = location.trim(),
                        startTime = start,
                        endTime = end,
                        isAllDay = allDay,
                        rrule = existing?.rrule.orEmpty(),
                        status = existing?.status ?: "CONFIRMED",
                        sequence = (existing?.sequence ?: 0) + 1,
                        color = color,
                        dirty = true
                    )
                    vm.saveEvent(event)
                    onSaved()
                },
                enabled = summary.isNotBlank() && (calendarId != null || existing != null),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Сохранить")
            }

            if (calendarId == null && existing == null) {
                Text(
                    text = "Сначала добавьте аккаунт и календарь",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        editingField?.let { field ->
            when (field) {
                "startDate" -> DatePickerDialog(
                    initialMillis = startMillis,
                    onDismiss = { editingField = null },
                    onConfirm = { picked ->
                        startMillis = withDatePart(startMillis, picked)
                        if (endMillis < startMillis) {
                            endMillis = if (allDay) {
                                val c = Calendar.getInstance().apply { timeInMillis = startMillis }
                                c.add(Calendar.DAY_OF_MONTH, 1)
                                c.timeInMillis
                            } else {
                                startMillis + 3_600_000L
                            }
                        }
                        editingField = null
                    }
                )
                "startTime" -> TimePickerDialog(
                    initialMillis = startMillis,
                    onDismiss = { editingField = null },
                    onConfirm = { picked ->
                        startMillis = withTimePart(startMillis, picked.first, picked.second)
                        if (endMillis < startMillis) endMillis = startMillis + 3_600_000L
                        editingField = null
                    }
                )
                "endDate" -> DatePickerDialog(
                    initialMillis = endMillis,
                    onDismiss = { editingField = null },
                    onConfirm = { picked ->
                        val target = withDatePart(endMillis, picked)
                        endMillis = if (allDay) {
                            val c = Calendar.getInstance().apply { timeInMillis = target }
                            c.add(Calendar.DAY_OF_MONTH, 1)
                            c.timeInMillis
                        } else {
                            target
                        }
                        editingField = null
                    }
                )
                "endTime" -> TimePickerDialog(
                    initialMillis = endMillis,
                    onDismiss = { editingField = null },
                    onConfirm = { picked ->
                        endMillis = withTimePart(endMillis, picked.first, picked.second)
                        editingField = null
                    }
                )
            }
        }
    }
}

@Composable
private fun PickerRow(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.outline)
    }
}

/**
 * Собственный мини-календарь вместо Material3 DatePicker: у стандартного виджета
 * фиксированная минимальная ширина ~360dp, и на узких экранах седьмая колонка
 * («Вс») обрезалась. Здесь 7 колонок делятся по weight, поэтому влезают всегда.
 */
@Composable
private fun DatePickerDialog(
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
                    text = "Выберите дату",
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
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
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

private data class DateCell(val year: Int, val month: Int, val day: Int)

/** 42 ячейки месяца: null — пустое место до первого числа. */
private fun buildDateCells(year: Int, month: Int): List<DateCell?> {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    initialMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (Pair<Int, Int>) -> Unit
) {
    val initial = remember { Calendar.getInstance().apply { timeInMillis = initialMillis } }
    val timeState = rememberTimePickerState(
        initialHour = initial.get(Calendar.HOUR_OF_DAY),
        initialMinute = initial.get(Calendar.MINUTE),
        is24Hour = true
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Выберите время",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                TimePicker(state = timeState)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Отмена") }
                    TextButton(onClick = {
                        onConfirm(timeState.hour to timeState.minute)
                    }) { Text("ОК") }
                }
            }
        }
    }
}

/** Дата из мини-календаря (локальная полночь) → timestamp с сохранением времени суток. */
private fun withDatePart(localMillis: Long, dateLocalMillis: Long): Long {
    val src = Calendar.getInstance().apply { timeInMillis = dateLocalMillis }
    val dst = Calendar.getInstance().apply { timeInMillis = localMillis }
    dst.set(Calendar.YEAR, src.get(Calendar.YEAR))
    dst.set(Calendar.MONTH, src.get(Calendar.MONTH))
    dst.set(Calendar.DAY_OF_MONTH, src.get(Calendar.DAY_OF_MONTH))
    return dst.timeInMillis
}

/** Локальные часы/минуты, перенесённые в timestamp с сохранением даты. */
private fun withTimePart(localMillis: Long, hour: Int, minute: Int): Long {
    val local = Calendar.getInstance().apply { timeInMillis = localMillis }
    local.set(Calendar.HOUR_OF_DAY, hour)
    local.set(Calendar.MINUTE, minute)
    local.set(Calendar.SECOND, 0)
    local.set(Calendar.MILLISECOND, 0)
    return local.timeInMillis
}

private fun describeRule(rrule: String): String {
    val upper = rrule.uppercase(Locale.US)
    return when {
        "FREQ=DAILY" in upper -> "ежедневно"
        "FREQ=WEEKLY" in upper -> "еженедельно"
        "FREQ=MONTHLY" in upper -> "ежемесячно"
        "FREQ=YEARLY" in upper -> "ежегодно"
        else -> rrule
    }
}