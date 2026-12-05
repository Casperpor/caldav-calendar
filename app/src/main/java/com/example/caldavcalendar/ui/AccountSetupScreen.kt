package com.example.caldavcalendar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.caldavcalendar.caldav.CalDavClient
import com.example.caldavcalendar.caldav.CalDavParser
import com.example.caldavcalendar.caldav.CalDavXml
import com.example.caldavcalendar.caldav.Res
import com.example.caldavcalendar.model.AccountEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AccountSetupScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    vm: AppViewModel = viewModel()
) {
    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    ScreenScaffold(title = "Новый аккаунт", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                label = { Text("URL сервера") },
                placeholder = { Text("https://cloud.example.com/") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Uri
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Имя пользователя") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Пароль") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Password
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Отображаемое имя") },
                placeholder = { Text("Рабочий") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    testing = true
                    message = null
                    scope.launch {
                        val account = AccountEntity(
                            serverUrl = serverUrl,
                            username = username,
                            password = password,
                            displayName = displayName
                        )
                        val result = withContext(Dispatchers.IO) {
                            val client = CalDavClient.create(account)
                            val body = CalDavXml.propfind(
                                listOf("displayname", "getctag", "sync-token", "resourcetype")
                            )
                            when (val r = client.propfind("/", 1, body)) {
                                is Res.Ok -> {
                                    val count = CalDavParser.parseCalendars(r.value, account.id).size
                                    if (count > 0) "ОК: найдено календарей — $count"
                                    else "ОК: соединение есть, но календари не найдены (будут добавлены как «/»)"
                                }
                                is Res.Err -> "Ошибка: ${r.error.message ?: "не удалось подключиться"}"
                            }
                        }
                        message = result
                        messageIsError = result.startsWith("Ошибка")
                        testing = false
                    }
                },
                enabled = !testing && serverUrl.isNotBlank() && username.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (testing) "Проверка…" else "Проверить соединение")
            }

            message?.let { text ->
                Text(
                    text = text,
                    fontSize = 13.sp,
                    color = if (messageIsError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }

            Button(
                onClick = {
                    vm.addAccount(serverUrl, username, password, displayName)
                    onSaved()
                },
                enabled = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Сохранить")
            }
        }
    }
}