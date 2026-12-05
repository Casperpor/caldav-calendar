package com.example.caldavcalendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.caldavcalendar.model.EventEntity
import com.example.caldavcalendar.sync.SyncProgressUi
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class CalView { MONTH, WEEK, DAY, AGENDA }

@Composable
fun CalendarScreen(
    onOpenAccounts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onCreateEvent: (String?) -> Unit,
    vm: AppViewModel = viewModel()
) {
    val calendars by vm.visibleCalendars.collectAsState(initial = emptyList())
    var anchor by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var view by remember { mutableStateOf(CalView.MONTH) }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val (rangeStart, rangeEnd) = remember(anchor, view) {
        when (view) {
            CalView.DAY -> dayRange(anchor)
            CalView.WEEK -> weekRange(anchor)
            else -> monthRange(anchor)
        }
    }
    val events by vm.eventsIn(rangeStart, rangeEnd).collectAsState(initial = emptyList())
    val progress by vm.syncProgress.collectAsState()
    val accountId = calendars.firstOrNull()?.accountId

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            WeekDrawer(
                anchor = anchor,
                onPickWeek = { monday ->
                    anchor = monday
                    view = CalView.WEEK
                    scope.launch { drawerState.close() }
                },
                onOpenAccounts = {
                    scope.launch { drawerState.close() }
                    onOpenAccounts()
                }
            )
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CalendarTopBar(
                anchor = anchor,
                view = view,
                onOpenDrawer = { scope.launch { drawerState.open() } },
                onPrev = { anchor = shift(anchor, view, -1) },
                onNext = { anchor = shift(anchor, view, +1) },
                onToday = { anchor = System.currentTimeMillis() },
                onViewChange = { v ->
                    view = v
                    scope.launch { if (drawerState.isOpen) drawerState.close() }
                },
                progress = progress,
                onSync = { accountId?.let { vm.syncRange(it, rangeStart, rangeEnd) } },
                onOpenSettings = onOpenSettings
            )

            Box(modifier = Modifier.fillMaxSize()) {
                when (view) {
                    CalView.MONTH -> MonthGrid(
                        anchor = anchor,
                        events = events,
                        onDayClick = { day ->
                            anchor = day
                            view = CalView.DAY
                        },
                        onEventClick = onOpenEvent
                    )
                    CalView.WEEK -> WeekView(
                        anchor = anchor,
                        events = events,
                        onDayClick = { day ->
                            anchor = day
                            view = CalView.DAY
                        },
                        onEventClick = onOpenEvent
                    )
                    CalView.DAY -> DayList(
                        anchor = anchor,
                        events = events,
                        onEventClick = onOpenEvent
                    )
                    CalView.AGENDA -> AgendaList(
                        events = events,
                        onEventClick = onOpenEvent
                    )
                }

                FloatingActionButton(
                    onClick = { onCreateEvent(calendars.firstOrNull()?.id) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(LocalIcons.Add, contentDescription = "Создать событие")
                }
            }
        }
    }
}

@Composable
private fun WeekDrawer(
    anchor: Long,
    onPickWeek: (Long) -> Unit,
    onOpenAccounts: () -> Unit
) {
    val weeks = remember(anchor) { buildWeekOptions(anchor) }
    val currentWeek = remember(anchor) { startOfWeek(anchor) }

    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .width(300.dp)
                .fillMaxSize()
                .padding(vertical = 12.dp)
        ) {
            Text(
                text = "Выбрать неделю",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(weeks, key = { it.first }) { (monday, label) ->
                    val selected = monday == currentWeek
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent
                            )
                            .clickable { onPickWeek(monday) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = LocalIcons.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                        )
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAccounts() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = LocalIcons.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.outline
                )
                Text(
                    text = "Аккаунты и календари",
                    fontSize = 14.sp,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun CalendarTopBar(
    anchor: Long,
    view: CalView,
    onOpenDrawer: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onViewChange: (CalView) -> Unit,
    progress: SyncProgressUi,
    onSync: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val title = remember(anchor, view) {
        when (view) {
            CalView.DAY -> SimpleDateFormat("EEE, d MMMM", Locale("ru"))
                .format(Date(anchor)).replaceFirstChar { it.uppercase() }
            CalView.WEEK -> weekLabel(startOfWeek(anchor))
            else -> SimpleDateFormat("MMMM yyyy", Locale("ru"))
                .format(Date(anchor)).replaceFirstChar { it.uppercase() }
        }
    }

    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenDrawer) {
                    Icon(LocalIcons.Menu, contentDescription = "Выбрать неделю")
                }
                IconButton(onClick = onPrev) { Text("‹", fontSize = 22.sp) }
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                )
                IconButton(onClick = onNext) { Text("›", fontSize = 22.sp) }
                IconButton(onClick = onToday) {
                    Icon(LocalIcons.CalendarMonth, contentDescription = "Сегодня")
                }
                IconButton(onClick = onSync, enabled = !progress.running) {
                    Icon(LocalIcons.Refresh, contentDescription = "Синхронизировать")
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(LocalIcons.Settings, contentDescription = "Настройки")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalView.entries.forEach { mode ->
                    val selected = mode == view
                    Text(
                        text = when (mode) {
                            CalView.MONTH -> "Месяц"
                            CalView.WEEK -> "Неделя"
                            CalView.DAY -> "День"
                            CalView.AGENDA -> "Список"
                        },
                        fontSize = 13.sp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { onViewChange(mode) }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
            if (progress.running || progress.message.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                ) {
                    if (progress.running) {
                        LinearProgressIndicator(
                            progress = { progress.fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }
                    Text(
                        text = if (progress.running) {
                            if (progress.total > 0) {
                                "${progress.phase}: ${progress.done} из ${progress.total}"
                            } else {
                                progress.phase
                            }
                        } else {
                            progress.message
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        }
    }
}

@Composable
private fun MonthGrid(
    anchor: Long,
    events: List<EventEntity>,
    onDayClick: (Long) -> Unit,
    onEventClick: (String) -> Unit
) {
    val cells = remember(anchor) { buildMonthCells(anchor) }
    val today = remember { startOfDay(System.currentTimeMillis()) }

    Column(modifier = Modifier.fillMaxSize().padding(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { label ->
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp)
                )
            }
        }

        for (row in 0 until 6) {
            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                for (col in 0 until 7) {
                    val index = row * 7 + col
                    val day = cells.getOrNull(index)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .padding(1.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (day != null && day == today) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else Color.Transparent
                            )
                            .then(
                                if (day != null) {
                                    Modifier.clickable { onDayClick(day) }
                                } else Modifier
                            )
                    ) {
                        if (day != null) {
                            val dayEvents = events.filter { isSameDay(it.startTime, day) }
                            Column(modifier = Modifier.padding(2.dp)) {
                                Text(
                                    text = formatDayNumber(day),
                                    fontSize = 12.sp,
                                    color = if (day == today) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal
                                )
                                dayEvents.take(2).forEach { event ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(12.dp)
                                            .padding(top = 1.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color(event.color))
                                            .clickable { onEventClick(event.id) }
                                    )
                                }
                                if (dayEvents.size > 2) {
                                    Text(
                                        text = "+${dayEvents.size - 2}",
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekView(
    anchor: Long,
    events: List<EventEntity>,
    onDayClick: (Long) -> Unit,
    onEventClick: (String) -> Unit
) {
    val days = remember(anchor) { buildWeekDays(anchor) }
    val today = remember { startOfDay(System.currentTimeMillis()) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 2.dp, vertical = 4.dp)
    ) {
        days.forEach { day ->
            val isToday = day == today
            val dayEvents = events
                .filter { isSameDay(it.startTime, day) }
                .sortedBy { it.startTime }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isToday) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .clickable { onDayClick(day) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = SimpleDateFormat("EEEEE", Locale("ru"))
                            .format(Date(day)).uppercase(Locale.US),
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        text = formatDayNumber(day),
                        fontSize = 14.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (isToday) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                )

                LazyColumn(
                    modifier = Modifier.fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(dayEvents, key = { it.id }) { event ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(event.color).copy(alpha = 0.18f))
                                .clickable { onEventClick(event.id) }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (event.isAllDay) "весь день" else formatTime(event.startTime),
                                fontSize = 8.sp,
                                color = Color(event.color)
                            )
                            Text(
                                text = event.summary.ifEmpty { "—" },
                                fontSize = 9.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayList(
    anchor: Long,
    events: List<EventEntity>,
    onEventClick: (String) -> Unit
) {
    val dayEvents = events
        .filter { isSameDay(it.startTime, anchor) }
        .sortedBy { it.startTime }

    if (dayEvents.isEmpty()) {
        EmptyState(
            icon = LocalIcons.CalendarMonth,
            title = "Нет событий",
            text = "На этот день ничего не запланировано"
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(dayEvents, key = { it.id }) { event ->
            EventRow(event = event, onClick = { onEventClick(event.id) })
        }
    }
}

@Composable
private fun AgendaList(
    events: List<EventEntity>,
    onEventClick: (String) -> Unit
) {
    if (events.isEmpty()) {
        EmptyState(
            icon = LocalIcons.CalendarMonth,
            title = "Событий нет",
            text = "Добавьте аккаунт или создайте событие"
        )
        return
    }

    val grouped = remember(events) {
        events.sortedBy { it.startTime }
            .groupBy { startOfDay(it.startTime) }
            .entries.toList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        grouped.forEach { (day, dayEvents) ->
            item(key = "header_$day") {
                Text(
                    text = formatDate(day),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                )
            }
            items(dayEvents, key = { it.id }) { event ->
                EventRow(event = event, onClick = { onEventClick(event.id) })
            }
        }
    }
}

@Composable
private fun EventRow(event: EventEntity, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(32.dp)
                .clip(CircleShape)
                .background(Color(event.color))
        )
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Text(
                text = event.summary.ifEmpty { "(без названия)" },
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (event.location.isNotEmpty()) {
                Text(
                    text = event.location,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = if (event.isAllDay) "весь день" else formatTime(event.startTime),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

// --- вспомогательные функции ---

/** Начало недели (понедельник) для anchor. */
private fun startOfWeek(anchor: Long): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = startOfDay(anchor) }
    while (cal.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) {
        cal.add(Calendar.DAY_OF_MONTH, -1)
    }
    return cal.timeInMillis
}

/** Подпись недели: «5 декабря – 11 декабря 2026». */
private fun weekLabel(monday: Long): String {
    val sundayCal = Calendar.getInstance().apply { timeInMillis = monday }
    sundayCal.add(Calendar.DAY_OF_MONTH, 6)
    val sunday = sundayCal.timeInMillis
    val fmt = SimpleDateFormat("d MMMM", Locale("ru"))
    val year = Calendar.getInstance().apply { timeInMillis = sunday }.get(Calendar.YEAR)
    return "${fmt.format(Date(monday))} – ${fmt.format(Date(sunday))} $year"
}

/** 13 недель вокруг недели anchor: подписи и понедельники. */
private fun buildWeekOptions(anchor: Long): List<Pair<Long, String>> {
    val base = startOfWeek(anchor)
    return (-6..6).map { offset ->
        val c = Calendar.getInstance().apply { timeInMillis = base }
        c.add(Calendar.DAY_OF_MONTH, offset * 7)
        val monday = startOfDay(c.timeInMillis)
        monday to weekLabel(monday)
    }
}

/** Семь дней недели (понедельник — воскресенье) с начала дня. */
private fun buildWeekDays(anchor: Long): List<Long> {
    val start = startOfWeek(anchor)
    return (0 until 7).map { offset ->
        val c = Calendar.getInstance().apply { timeInMillis = start }
        c.add(Calendar.DAY_OF_MONTH, offset)
        startOfDay(c.timeInMillis)
    }
}

private fun buildMonthCells(anchor: Long): List<Long?> {
    val cal = Calendar.getInstance()
    cal.timeInMillis = anchor
    cal.set(Calendar.DAY_OF_MONTH, 1)
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)

    val first = cal.timeInMillis
    val offset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 // понедельник = 0
    cal.add(Calendar.MONTH, 1)
    val last = cal.timeInMillis - 1
    val daysInMonth = Calendar.getInstance().apply { timeInMillis = last }.get(Calendar.DAY_OF_MONTH)

    val cells = mutableListOf<Long?>()
    repeat(offset) { cells.add(null) }
    for (d in 0 until daysInMonth) {
        val c = Calendar.getInstance().apply { timeInMillis = first }
        c.add(Calendar.DAY_OF_MONTH, d)
        cells.add(startOfDay(c.timeInMillis))
    }
    while (cells.size < 42) cells.add(null)
    return cells
}

private fun shift(anchor: Long, view: CalView, direction: Int): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = anchor
    when (view) {
        CalView.DAY -> cal.add(Calendar.DAY_OF_MONTH, direction)
        CalView.WEEK -> cal.add(Calendar.DAY_OF_MONTH, direction * 7)
        CalView.MONTH -> cal.add(Calendar.MONTH, direction)
        CalView.AGENDA -> cal.add(Calendar.MONTH, direction)
    }
    return cal.timeInMillis
}

private fun isSameDay(a: Long, b: Long): Boolean = startOfDay(a) == startOfDay(b)

private fun formatDayNumber(day: Long): String =
    SimpleDateFormat("d", Locale.getDefault()).format(Date(day))