package com.example.caldavcalendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.DatePicker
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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

private val dateTimeFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru"))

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
                label = "Начало",
                value = if (allDay) {
                    SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(Date(startMillis))
                } else {
                    dateTimeFormat.format(Date(startMillis))
                },
                onClick = { editingField = "start" }
            )

            PickerRow(
                label = "Конец",
                value = if (allDay) {
                    SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(Date(endMillis))
                } else {
                    dateTimeFormat.format(Date(endMillis))
                },
                onClick = { editingField = "end" }
            )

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
            DateTimePickerDialog(
                initialMillis = if (field == "start") startMillis else endMillis,
                allDay = allDay,
                onDismiss = { editingField = null },
                onConfirm = { picked ->
                    if (field == "start") {
                        startMillis = picked
                        if (endMillis <= picked) {
                            endMillis = if (allDay) {
                                val c = Calendar.getInstance().apply { timeInMillis = picked }
                                c.add(Calendar.DAY_OF_MONTH, 1)
                                c.timeInMillis
                            } else {
                                picked + 3_600_000L
                            }
                        }
                    } else {
                        endMillis = picked
                    }
                    editingField = null
                }
            )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimePickerDialog(
    initialMillis: Long,
    allDay: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initial = remember { Calendar.getInstance().apply { timeInMillis = initialMillis } }
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = toUtcMidnight(initialMillis)
    )
    val timeState = rememberTimePickerState(
        initialHour = initial.get(Calendar.HOUR_OF_DAY),
        initialMinute = initial.get(Calendar.MINUTE),
        is24Hour = true
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (allDay) "Выберите дату" else "Выберите дату и время",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                DatePicker(state = dateState, showModeToggle = false)

                if (!allDay) {
                    TimePicker(state = timeState)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Отмена") }
                    TextButton(onClick = {
                        val pickedDate = dateState.selectedDateMillis
                            ?: toUtcMidnight(initialMillis)
                        val hour = if (allDay) 0 else timeState.hour
                        val minute = if (allDay) 0 else timeState.minute
                        onConfirm(combineUtcDateWithLocalTime(pickedDate, hour, minute))
                    }) { Text("ОК") }
                }
            }
        }
    }
}

/** Локальная дата → UTC-полночь (формат, который ожидает DatePicker). */
private fun toUtcMidnight(localMillis: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = localMillis }
    val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utc.clear()
    utc.set(
        local.get(Calendar.YEAR),
        local.get(Calendar.MONTH),
        local.get(Calendar.DAY_OF_MONTH),
        0, 0, 0
    )
    return utc.timeInMillis
}

/** Дата из DatePicker (UTC-полночь) + локальные часы/минуты → локальный timestamp. */
private fun combineUtcDateWithLocalTime(dateUtcMillis: Long, hour: Int, minute: Int): Long {
    val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    utc.timeInMillis = dateUtcMillis
    val year = utc.get(Calendar.YEAR)
    val month = utc.get(Calendar.MONTH)
    val day = utc.get(Calendar.DAY_OF_MONTH)
    val local = Calendar.getInstance()
    local.clear()
    local.set(year, month, day, hour, minute, 0)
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