package com.example.caldavcalendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.caldavcalendar.model.AccountEntity
import com.example.caldavcalendar.model.CalendarEntity

@Composable
fun AccountsScreen(
    onBack: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenCalendars: (String) -> Unit,
    vm: AppViewModel = viewModel()
) {
    val accounts by vm.accounts.collectAsState(initial = emptyList())
    var pendingDelete by remember { mutableStateOf<AccountEntity?>(null) }

    ScreenScaffold(title = "Аккаунты", onBack = onBack) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (accounts.isEmpty()) {
                    EmptyState(
                        icon = Icons.Default.AccountCircle,
                        title = "Нет аккаунтов",
                        text = "Добавьте CalDAV-аккаунт для синхронизации календарей",
                        actionLabel = "Добавить аккаунт",
                        onAction = onAddAccount
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(accounts, key = { it.id }) { account ->
                            AccountCard(
                                account = account,
                                onOpenCalendars = { onOpenCalendars(account.id) },
                                onSync = { vm.syncNow(account.id) },
                                onEdit = { onOpenCalendars(account.id) },
                                onDelete = { pendingDelete = account }
                            )
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = onAddAccount,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Добавить аккаунт")
            }
        }
    }

    pendingDelete?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Удалить аккаунт?") },
            text = { Text("Аккаунт «${account.displayName}» и все его календари будут удалены с устройства.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteAccount(account.id)
                    pendingDelete = null
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun AccountCard(
    account: AccountEntity,
    onOpenCalendars: () -> Unit,
    onSync: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenCalendars),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.displayName.ifEmpty { account.username },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = account.serverUrl,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onSync) {
                    Icon(Icons.Default.Refresh, contentDescription = "Синхронизировать")
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Календари")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Удалить",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusChip(
                    text = account.lastSyncResult.ifEmpty { "не синхронизирован" },
                    color = when (account.lastSyncResult) {
                        "OK" -> MaterialTheme.colorScheme.primary
                        "PARTIAL" -> Color(0xFFEF6C00)
                        "ERROR" -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.outline
                    }
                )
                Text(
                    text = "синхр.: ${formatSyncTime(account.lastSyncAt)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            if (account.lastSyncError.isNotEmpty()) {
                Text(
                    text = account.lastSyncError,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
fun CalendarsScreen(
    accountId: String,
    onBack: () -> Unit,
    vm: AppViewModel = viewModel()
) {
    val calendars by vm.calendarsOf(accountId).collectAsState(initial = emptyList())
    val visibleCount = calendars.count { it.isVisible }

    ScreenScaffold(title = "Календари", onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = "Отмечено $visibleCount из ${calendars.size}. Скрытые календари не показываются в календаре.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (calendars.isEmpty()) {
                EmptyState(
                    icon = Icons.Default.AccountCircle,
                    title = "Календари не найдены",
                    text = "Проверьте адрес сервера и данные аккаунта"
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(calendars, key = { it.id }) { calendar ->
                        CalendarRow(
                            calendar = calendar,
                            onToggle = { vm.setCalendarVisible(calendar.id, !calendar.isVisible) },
                            onRename = { name -> vm.updateCalendar(calendar.id, name, calendar.color) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarRow(
    calendar: CalendarEntity,
    onToggle: () -> Unit,
    onRename: (String) -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var name by remember(calendar.id) { mutableStateOf(calendar.displayName) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = calendar.isVisible, onCheckedChange = { onToggle() })

        Box(
            modifier = Modifier
                .padding(start = 4.dp)
                .size(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(calendar.color))
        )

        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = calendar.displayName,
                fontSize = 15.sp,
                fontWeight = if (calendar.isVisible) FontWeight.Medium else FontWeight.Normal,
                color = if (calendar.isVisible) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.outline
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(calendar.serverPath)
                    if (calendar.isReadOnly) append(" · только чтение")
                    if (calendar.lastSyncedAt > 0) {
                        append(" · синхр. ${formatSyncTime(calendar.lastSyncedAt)}")
                    }
                },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(onClick = { editing = true }) {
            Icon(Icons.Default.Edit, contentDescription = "Переименовать")
        }
    }

    if (editing) {
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Название календаря") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) onRename(name.trim())
                    editing = false
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text("Отмена") }
            }
        )
    }
}