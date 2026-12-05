package com.example.caldavcalendar.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import com.example.caldavcalendar.ui.theme.CalDavTheme

sealed interface Screen {
    data object Calendar : Screen
    data object Accounts : Screen
    data object Settings : Screen
    data object Diagnostics : Screen
    data object AccountSetup : Screen
    data class Calendars(val accountId: String) : Screen
    data class EventDetail(val eventId: String) : Screen
    data class EventEdit(val eventId: String?, val calendarId: String?) : Screen
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.caldavcalendar.debug.LogStore.i("MainActivity", "onCreate")
        setContent {
            CalDavTheme {
                CalDavApp()
            }
        }
    }
}

@Composable
private fun CalDavApp() {
    val backStack = remember { mutableStateListOf<Screen>(Screen.Calendar) }
    val current = backStack.last()

    val navigate: (Screen) -> Unit = { backStack.add(it) }
    val pop: () -> Unit = {
        if (backStack.size > 1) backStack.removeAt(backStack.size - 1)
    }

    BackHandler(enabled = backStack.size > 1) { pop() }

    when (current) {
        Screen.Calendar -> CalendarScreen(
            onOpenAccounts = { navigate(Screen.Accounts) },
            onOpenSettings = { navigate(Screen.Settings) },
            onOpenEvent = { id -> navigate(Screen.EventDetail(id)) },
            onCreateEvent = { calendarId -> navigate(Screen.EventEdit(null, calendarId)) }
        )

        Screen.Accounts -> AccountsScreen(
            onBack = pop,
            onAddAccount = { navigate(Screen.AccountSetup) },
            onOpenCalendars = { id -> navigate(Screen.Calendars(id)) }
        )

        Screen.AccountSetup -> AccountSetupScreen(
            onBack = pop,
            onSaved = pop
        )

        is Screen.Calendars -> CalendarsScreen(
            accountId = current.accountId,
            onBack = pop
        )

        Screen.Settings -> SettingsScreen(
            onBack = pop,
            onOpenDiagnostics = { navigate(Screen.Diagnostics) }
        )

        Screen.Diagnostics -> DiagnosticsScreen(onBack = pop)

        is Screen.EventDetail -> EventDetailScreen(
            eventId = current.eventId,
            onBack = pop,
            onEdit = { id -> navigate(Screen.EventEdit(id, null)) }
        )

        is Screen.EventEdit -> EventEditScreen(
            eventId = current.eventId,
            calendarId = current.calendarId,
            onBack = pop,
            onSaved = pop
        )
    }
}