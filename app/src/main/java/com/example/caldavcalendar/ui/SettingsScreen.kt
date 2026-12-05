package com.example.caldavcalendar.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.caldavcalendar.model.AccountEntity

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit = {},
    vm: AppViewModel = viewModel()
) {
    val accounts by vm.accounts.collectAsState(initial = emptyList())

    ScreenScaffold(title = "Настройки", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Аккаунты", fontSize = 16.sp, fontWeight = FontWeight.Bold)

            if (accounts.isEmpty()) {
                Text(
                    "Аккаунтов нет",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.outline
                )
            } else {
                accounts.forEach { account ->
                    AccountSyncRow(
                        account = account,
                        onToggle = { enabled ->
                            vm.updateAccount(
                                account.copy(
                                    autoSync = enabled,
                                    isEnabled = enabled
                                )
                            )
                        }
                    )
                }
            }

            Button(
                onClick = { accounts.forEach { vm.syncNow(it.id) } },
                enabled = accounts.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Синхронизировать всё")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenDiagnostics)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = LocalIcons.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text("Логи и отладка", fontSize = 15.sp)
                            Text(
                                "Включение, размер, копирование в буфер",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                    Text("›", fontSize = 18.sp, color = MaterialTheme.colorScheme.outline)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            Text("О приложении", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            InfoRow("Версия", "1.0")
            InfoRow("Протокол", "CalDAV (RFC 4791) / WebDAV (RFC 4918)")
            InfoRow("Формат данных", "iCalendar (RFC 5545)")
            InfoRow("Хранилище", "Room (SQLite), офлайн-доступ")
            InfoRow(
                "Серверы",
                "Nextcloud, ownCloud, Baïkal, Radicale, Apple Calendar, Google (CalDAV), Exchange"
            )
        }
    }
}

@Composable
private fun AccountSyncRow(
    account: AccountEntity,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = account.displayName.ifEmpty { account.username },
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = buildString {
                    append(if (account.autoSync) "каждые ${account.syncIntervalMinutes} мин" else "выключена")
                    append(" · ")
                    append(account.lastSyncResult.ifEmpty { "нет данных" })
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Switch(checked = account.autoSync, onCheckedChange = onToggle)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.outline)
        Text(
            value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}