package com.example.caldavcalendar.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.caldavcalendar.debug.LogStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(LogStore.enabled) }
    var sizeKb by remember { mutableLongStateOf(0L) }
    var fromMillis by remember { mutableLongStateOf(0L) }
    var untilMillis by remember { mutableLongStateOf(0L) }
    var showFrom by remember { mutableStateOf(false) }
    var showUntil by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refreshSize() {
        sizeKb = LogStore.sizeBytes() / 1024
    }

    LaunchedEffect(Unit) { refreshSize() }

    fun copy(text: String, what: String) {
        if (text.isBlank()) {
            message = "Нет записей: $what"
            return
        }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("caldav-log", text))
        message = "Скопировано: $what (${text.length} симв.)"
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Top
    ) {
        TopAppBar(
            title = { Text("Диагностика") },
            modifier = Modifier.fillMaxWidth(),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface
            ),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(LocalIcons.ArrowBack, contentDescription = "Назад")
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Вести логи", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = "Журнал пишется в файл (JSONL), лимит 500 КБ с ротацией",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            LogStore.enabled = it
                            refreshSize()
                        }
                    )
                }
                Divider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Размер журнала", fontSize = 15.sp)
                    Text(
                        text = "$sizeKb КБ из 500 КБ",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Копировать в буфер", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Divider(modifier = Modifier.padding(vertical = 12.dp))

                    Button(
                        onClick = {
                            copy(LogStore.header() + "\n" + LogStore.sinceAppStart(), "с открытия приложения")
                            refreshSize()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("С открытия приложения") }

                    Button(
                        onClick = {
                            copy(LogStore.header() + "\n" + LogStore.all(), "весь журнал")
                            refreshSize()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Весь журнал") }

                    Divider(modifier = Modifier.padding(vertical = 12.dp))
                    Text("С какого момента", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showFrom = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (fromMillis > 0) {
                                SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(fromMillis))
                            } else {
                                "не задано"
                            },
                            fontSize = 14.sp
                        )
                        Text("›", fontSize = 18.sp, color = MaterialTheme.colorScheme.outline)
                    }

                    Text("По какой момент", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showUntil = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (untilMillis > 0) {
                                SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(untilMillis))
                            } else {
                                "не задано"
                            },
                            fontSize = 14.sp
                        )
                        Text("›", fontSize = 18.sp, color = MaterialTheme.colorScheme.outline)
                    }

                    Button(
                        onClick = {
                            copy(
                                LogStore.header() + "\n" + LogStore.export(fromMillis, untilMillis, false),
                                "выбранный период"
                            )
                            refreshSize()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Копировать выбранный период") }

                    if (fromMillis > 0 || untilMillis > 0) {
                        Button(
                            onClick = {
                                fromMillis = 0L
                                untilMillis = 0L
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Сбросить период") }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Обслуживание", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Divider(modifier = Modifier.padding(vertical = 12.dp))
                    Button(
                        onClick = {
                            LogStore.clear()
                            refreshSize()
                            message = "Журнал очищен"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Очистить журнал") }
                }
            }

            message?.let {
                Text(
                    text = it,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(
                text = "Формат: JSONL, где t — epoch ms, lv — уровень (D/I/W/E), sid — сеанс, th — поток, ver — версия, err — стек.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    if (showFrom) {
        MiniDatePickerDialog(
            title = "С какого момента",
            initialMillis = fromMillis.takeIf { it > 0 } ?: System.currentTimeMillis(),
            onDismiss = { showFrom = false },
            onConfirm = {
                fromMillis = it
                showFrom = false
            }
        )
    }

    if (showUntil) {
        MiniDatePickerDialog(
            title = "По какой момент",
            initialMillis = untilMillis.takeIf { it > 0 } ?: System.currentTimeMillis(),
            onDismiss = { showUntil = false },
            onConfirm = {
                untilMillis = it + 86_400_000L - 1
                showUntil = false
            }
        )
    }
}