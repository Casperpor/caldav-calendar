package com.example.caldavcalendar.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.caldavcalendar.caldav.CalDavClient
import com.example.caldavcalendar.caldav.CalDavParser
import com.example.caldavcalendar.caldav.CalDavXml
import com.example.caldavcalendar.caldav.Res
import com.example.caldavcalendar.data.CalDavDatabase
import com.example.caldavcalendar.model.AccountEntity
import com.example.caldavcalendar.model.CalendarEntity
import com.example.caldavcalendar.model.EventEntity
import com.example.caldavcalendar.sync.SyncProgress
import com.example.caldavcalendar.sync.SyncScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val db = CalDavDatabase.get(app)

    val accounts: Flow<List<AccountEntity>> = db.accountDao().observeAll()
    val visibleCalendars: Flow<List<CalendarEntity>> = db.calendarDao().observeVisible()

    /** Прогресс синхронизации для индикатора в шапке. */
    val syncProgress = SyncProgress.state

    fun calendarsOf(accountId: String): Flow<List<CalendarEntity>> =
        db.calendarDao().observeByAccount(accountId)

    fun eventsIn(start: Long, end: Long): Flow<List<EventEntity>> =
        db.eventDao().observeInRange(start, end)

    fun eventOf(id: String): Flow<EventEntity?> = db.eventDao().observeById(id)

    // --- аккаунты ---

    fun addAccount(
        serverUrl: String,
        username: String,
        password: String,
        displayName: String
    ) = viewModelScope.launch {
        val account = AccountEntity(
            serverUrl = serverUrl.trim(),
            username = username.trim(),
            password = password,
            displayName = displayName.trim().ifEmpty { username.trim() }
        )
        db.accountDao().insert(account)
        discoverCalendars(account)
        if (account.autoSync) {
            SyncScheduler.schedulePeriodic(getApplication(), account)
        }
        SyncScheduler.syncNow(getApplication(), account.id, force = true)
    }

    fun updateAccount(account: AccountEntity) = viewModelScope.launch {
        db.accountDao().update(account)
        if (account.autoSync && account.isEnabled) {
            SyncScheduler.schedulePeriodic(getApplication(), account)
        } else {
            SyncScheduler.cancel(getApplication(), account.id)
        }
    }

    fun deleteAccount(id: String) = viewModelScope.launch {
        SyncScheduler.cancel(getApplication(), id)
        db.calendarDao().deleteByAccountId(id)
        db.accountDao().deleteById(id)
    }

    fun syncNow(accountId: String, start: Long = 0L, end: Long = 0L, force: Boolean = false) {
        SyncScheduler.syncNow(getApplication(), accountId, start, end, force)
    }

    /** Синхронизация открытого в календаре диапазона. */
    fun syncRange(accountId: String, start: Long, end: Long) {
        SyncScheduler.syncNow(getApplication(), accountId, start, end, force = false)
    }

    /** PROPFIND по корнюprincipal: находим все календари пользователя. */
    fun discoverCalendars(account: AccountEntity) = viewModelScope.launch {
        val client = CalDavClient.create(account)
        val body = CalDavXml.propfind(
            listOf("displayname", "calendar-color", "getctag", "sync-token", "resourcetype")
        )
        when (val r = client.propfind("/", 1, body)) {
            is Res.Ok -> {
                val found = CalDavParser.parseCalendars(r.value, account.id)
                if (found.isNotEmpty()) {
                    db.calendarDao().insertAll(found)
                } else {
                    // KV-серверы без автодискавери: пробуем корень как единственный календарь
                    db.calendarDao().insert(
                        CalendarEntity(
                            accountId = account.id,
                            serverPath = "/",
                            displayName = account.displayName.ifEmpty { "Календарь" }
                        )
                    )
                }
            }
            is Res.Err -> {
                db.calendarDao().insert(
                    CalendarEntity(
                        accountId = account.id,
                        serverPath = "/",
                        displayName = account.displayName.ifEmpty { "Календарь" }
                    )
                )
            }
        }
    }

    // --- календари ---

    fun setCalendarVisible(id: String, visible: Boolean) = viewModelScope.launch {
        db.calendarDao().setVisible(id, visible)
    }

    fun updateCalendar(id: String, name: String, color: Int) = viewModelScope.launch {
        db.calendarDao().updateAppearance(id, name, color)
    }

    // --- события ---

    fun saveEvent(event: EventEntity) = viewModelScope.launch {
        val existing = db.eventDao().getById(event.id)
        if (existing == null) {
            db.eventDao().insert(event.copy(dirty = true))
        } else {
            db.eventDao().update(event.copy(dirty = true))
        }
        db.calendarDao().getById(event.calendarId)?.let {
            SyncScheduler.syncNow(getApplication(), it.accountId)
        }
    }

    fun deleteEvent(id: String) = viewModelScope.launch {
        db.eventDao().markDeleted(id, System.currentTimeMillis())
        val event = db.eventDao().getById(id)
        db.calendarDao().getById(event?.calendarId ?: "")?.let {
            SyncScheduler.syncNow(getApplication(), it.accountId)
        }
    }
}