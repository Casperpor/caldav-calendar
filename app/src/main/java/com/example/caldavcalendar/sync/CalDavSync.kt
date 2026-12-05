package com.example.caldavcalendar.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import androidx.room.runInTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.example.caldavcalendar.caldav.CalDavClient
import com.example.caldavcalendar.caldav.CalDavException
import com.example.caldavcalendar.caldav.CalDavParser
import com.example.caldavcalendar.caldav.CalDavXml
import com.example.caldavcalendar.caldav.Res
import com.example.caldavcalendar.data.CalDavDatabase
import com.example.caldavcalendar.model.AccountEntity
import com.example.caldavcalendar.model.CalendarEntity
import com.example.caldavcalendar.model.EventEntity
import java.util.Calendar
import java.util.concurrent.TimeUnit

class CalDavSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val db = CalDavDatabase.get(context)

    override suspend fun doWork(): ListenableWorker.Result {
        val accountId = inputData.getString("account_id")
            ?: return ListenableWorker.Result.failure()

        val force = inputData.getBoolean("force", false)
        val account = db.accountDao().getById(accountId)
            ?: return ListenableWorker.Result.failure()

        if (!account.isEnabled) return ListenableWorker.Result.success()

        var failures = 0
        val calendars = db.calendarDao().getByAccount(accountId).filter { it.isVisible }

        for (calendar in calendars) {
            try {
                syncCalendar(account, calendar, force)
            } catch (e: Exception) {
                failures++
                Log.e(TAG, "sync failed: ${calendar.displayName}", e)
            }
        }

        val result = if (failures == 0) "OK" else "PARTIAL"
        val error = if (failures == 0) "" else "$failures calendar(s) failed"
        db.accountDao().updateSyncResult(accountId, System.currentTimeMillis(), result, error)

        return if (failures == 0) {
            ListenableWorker.Result.success()
        } else {
            ListenableWorker.Result.retry()
        }
    }

    private suspend fun syncCalendar(account: AccountEntity, calendar: CalendarEntity, force: Boolean) {
        val client = CalDavClient.create(account)

        // 1. Свойства календаря: ctag + sync-token
        val prop = client.propfind(calendar.serverPath, 0, CalDavXml.propfind(listOf("displayname", "getctag", "sync-token")))
        val serverCtag: String
        val serverToken: String
        when (prop) {
            is Res.Ok -> {
                val parsed = CalDavParser.parseCalendars(prop.value, account.id)
                val match = parsed.firstOrNull { it.serverPath == calendar.serverPath }
                serverCtag = match?.ctag.orEmpty()
                serverToken = match?.syncToken.orEmpty()
                if (match != null && match.displayName != calendar.displayName) {
                    db.calendarDao().updateAppearance(calendar.id, match.displayName, match.color)
                }
            }
            is Res.Err -> {
                if (prop.error is CalDavException && prop.error.code == 404) {
                    db.calendarDao().deleteById(calendar.id)
                    return
                }
                throw prop.error
            }
        }

        if (!force && serverCtag.isNotEmpty() && serverCtag == calendar.ctag) return

        // 2. Получение изменений
        val incoming: List<EventEntity> = if (calendar.syncToken.isEmpty() || serverToken.isEmpty()) {
            fullQuery(client, calendar, account.id)
        } else {
            incremental(client, calendar, account.id, serverToken)
        }

        // 3. Применение
        applyChanges(calendar, account.id, incoming, serverCtag, serverToken)
    }

    private fun fullQuery(client: CalDavClient, calendar: CalendarEntity, accountId: String): List<EventEntity> {
        val cal = Calendar.getInstance()
        cal.add(Calendar.YEAR, -2)
        val start = CalDavParser.toUtc(cal.timeInMillis)
        cal.add(Calendar.YEAR, 4)
        val end = CalDavParser.toUtc(cal.timeInMillis)

        return when (val r = client.report(calendar.serverPath, CalDavXml.calendarQuery(start, end))) {
            is Res.Ok -> CalDavParser.parseEvents(r.value, calendar.id, accountId, calendar.color)
            is Res.Err -> throw r.error
        }
    }

    private fun incremental(
        client: CalDavClient,
        calendar: CalendarEntity,
        accountId: String,
        token: String
    ): List<EventEntity> {
        return when (val r = client.report(calendar.serverPath, CalDavXml.syncCollection(token))) {
            is Res.Ok -> CalDavParser.parseEvents(r.value, calendar.id, accountId, calendar.color)
            is Res.Err -> {
                // sync-token устарел — падаем в полную синхронизацию
                fullQuery(client, calendar, accountId)
            }
        }
    }

    private suspend fun applyChanges(
        calendar: CalendarEntity,
        accountId: String,
        incoming: List<EventEntity>,
        ctag: String,
        token: String
    ) {
        val local = db.eventDao().getInRange(0, Long.MAX_VALUE).filter { it.calendarId == calendar.id }
        val localByUid = local.associateBy { it.uid }
        val incomingByUid = incoming.associateBy { it.uid }

        val toInsert = mutableListOf<EventEntity>()
        val toUpdate = mutableListOf<EventEntity>()

        for (event in incoming) {
            val existing = localByUid[event.uid]
            when {
                existing == null -> toInsert.add(event.copy(dirty = false, isDeleted = false))
                existing.dirty -> {
                    // локальные правки важнее — не затираем, но обновим etag при следующей отправке
                }
                existing.etag != event.etag || existing.isDeleted ->
                    toUpdate.add(event.copy(id = existing.id, dirty = false, isDeleted = false))
            }
        }

        // Исчезнувшие на сервере
        for (event in local) {
            if (!incomingByUid.containsKey(event.uid) && !event.isDeleted) {
                toUpdate.add(event.copy(isDeleted = true, dirty = false))
            }
        }

        db.runInTransaction {
            toInsert.forEach { db.eventDao().insert(it) }
            toUpdate.forEach { db.eventDao().update(it) }
        }

        db.calendarDao().updateSyncInfo(calendar.id, ctag, token, System.currentTimeMillis())
    }

    companion object {
        private const val TAG = "CalDavSync"
    }
}

object SyncScheduler {

    private const val TAG = "SyncScheduler"

    fun schedulePeriodic(context: Context, account: AccountEntity) {
        val request = PeriodicWorkRequestBuilder<CalDavSyncWorker>(
            account.syncIntervalMinutes.coerceAtLeast(5).toLong(), TimeUnit.MINUTES
        )
            .setInputData(workDataOf("account_id" to account.id))
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "caldav_${account.id}",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancel(context: Context, accountId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("caldav_$accountId")
    }

    fun syncNow(context: Context, accountId: String, force: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<CalDavSyncWorker>()
            .setInputData(workDataOf("account_id" to accountId, "force" to force))
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "caldav_now_$accountId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun rescheduleAll(context: Context) {
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch {
            val db = CalDavDatabase.get(context)
            db.accountDao().getEnabled().forEach { account ->
                if (account.autoSync) schedulePeriodic(context, account)
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Log.d("BootReceiver", "rescheduling sync")
            SyncScheduler.rescheduleAll(context)
        }
    }
}