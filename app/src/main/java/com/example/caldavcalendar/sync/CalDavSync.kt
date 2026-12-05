package com.example.caldavcalendar.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.caldavcalendar.caldav.CalDavClient
import com.example.caldavcalendar.caldav.CalDavParser
import com.example.caldavcalendar.caldav.CalDavXml
import com.example.caldavcalendar.caldav.Res
import com.example.caldavcalendar.data.CalDavDatabase
import com.example.caldavcalendar.debug.LogStore
import com.example.caldavcalendar.model.AccountEntity
import com.example.caldavcalendar.model.CalendarEntity
import com.example.caldavcalendar.model.EventEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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

        val account = db.accountDao().getById(accountId)
            ?: return ListenableWorker.Result.failure()
        if (!account.isEnabled) return ListenableWorker.Result.success()

        val force = inputData.getBoolean("force", false)
        val requestedStart = inputData.getLong("start", 0L)
        val requestedEnd = inputData.getLong("end", 0L)

        // Окно по умолчанию: месяц назад — три месяца вперёд.
        val defaultStart = defaultWindowStart()
        val defaultEnd = defaultWindowEnd()

        val start = if (requestedStart > 0L) requestedStart else defaultStart
        val end = if (requestedEnd > 0L) requestedEnd else defaultEnd
        // Полная синхронизация (с удалением отсутствующих) только когда окно не задано.
        val fullSync = requestedStart <= 0L && requestedEnd <= 0L

        SyncProgress.start("Подготовка")

        var failures = 0
        var total = 0
        var done = 0

        val calendars = db.calendarDao().getByAccount(accountId).filter { it.isVisible }
        LogStore.i(
            "CalDavSync",
            "start account=${account.displayName.ifEmpty { account.username }} calendars=${calendars.size} " +
                "range=${start}..${end} full=$fullSync force=$force"
        )
        if (calendars.isEmpty()) {
            SyncProgress.finish("Нет видимых календарей")
            db.accountDao().updateSyncResult(accountId, System.currentTimeMillis(), "OK", "")
            return ListenableWorker.Result.success()
        }

        for (calendar in calendars) {
            try {
                val incoming = fetchEvents(
                    client = CalDavClient.create(account),
                    calendar = calendar,
                    accountId = accountId,
                    start = start,
                    end = end,
                    force = force
                )
                LogStore.d("CalDavSync", "calendar=${calendar.displayName} incoming=${incoming.size}")
                total += incoming.size
                SyncProgress.setTotal(total)
                applyChanges(calendar, incoming, fullSync)
                done += incoming.size
                SyncProgress.advance(done)
            } catch (e: Exception) {
                failures++
                LogStore.e("CalDavSync", "calendar failed: ${calendar.displayName}", e)
                Log.e(TAG, "sync failed: ${calendar.displayName}", e)
            }
        }

        val result = if (failures == 0) "OK" else "PARTIAL"
        val error = if (failures == 0) "" else "$failures calendar(s) failed"
        db.accountDao().updateSyncResult(accountId, System.currentTimeMillis(), result, error)

        return if (failures == 0) {
            SyncProgress.finish("Готово: $done")
            ListenableWorker.Result.success()
        } else {
            SyncProgress.fail("Ошибка: $failures")
            ListenableWorker.Result.retry()
        }
    }

    /** События за диапазон: сначала sync-collection, при неудаче — calendar-query. */
    private suspend fun fetchEvents(
        client: CalDavClient,
        calendar: CalendarEntity,
        accountId: String,
        start: Long,
        end: Long,
        force: Boolean
    ): List<EventEntity> {
        val ctag = refreshCtag(client, calendar, accountId)
        LogStore.d("CalDavSync", "ctag=${ctag.ifEmpty { "-" }} token=${calendar.syncToken.ifEmpty { "-" }}")

        val useIncremental = !force && calendar.syncToken.isNotEmpty()
        if (useIncremental) {
            val tokenResult = client.report(calendar.serverPath, CalDavXml.syncCollection(calendar.syncToken))
            if (tokenResult is Res.Ok) {
                LogStore.d("CalDavSync", "method=sync-collection")
                return CalDavParser.parseEvents(tokenResult.value, calendar.id, accountId, calendar.color)
            }
            LogStore.w("CalDavSync", "sync-collection failed, fallback to calendar-query")
        }

        val query = client.report(calendar.serverPath, CalDavXml.calendarQuery(CalDavParser.toUtc(start), CalDavParser.toUtc(end)))
        if (query is Res.Ok) {
            LogStore.d("CalDavSync", "method=calendar-query")
            db.calendarDao().updateSyncInfo(calendar.id, ctag, calendar.syncToken, System.currentTimeMillis())
            return CalDavParser.parseEvents(query.value, calendar.id, accountId, calendar.color)
        }
        LogStore.w("CalDavSync", "calendar-query failed: ${(query as Res.Err).error.message}")

        // Последняя попытка: запрос без time-range (некоторые серверы его не поддерживают).
        val loose = client.report(calendar.serverPath, CalDavXml.syncCollection(""))
        if (loose is Res.Ok) {
            LogStore.d("CalDavSync", "method=sync-collection-no-token")
            return CalDavParser.parseEvents(loose.value, calendar.id, accountId, calendar.color)
        }
        throw query.error
    }

    /** ctag нужен, чтобы понять, менялось ли что-то; ошибки не критичны. */
    private suspend fun refreshCtag(client: CalDavClient, calendar: CalendarEntity, accountId: String): String {
        val prop = client.propfind(calendar.serverPath, 0, CalDavXml.propfind(listOf("displayname", "getctag", "sync-token")))
        if (prop is Res.Ok) {
            val parsed = CalDavParser.parseCalendars(prop.value, accountId)
            val match = parsed.firstOrNull { it.serverPath == calendar.serverPath }
            return match?.ctag.orEmpty()
        }
        return calendar.ctag
    }

    private suspend fun applyChanges(
        calendar: CalendarEntity,
        incoming: List<EventEntity>,
        fullSync: Boolean
    ) {
        val local = db.eventDao().getByCalendar(calendar.id)
        val localByUid = local.associateBy { it.uid }
        val incomingByUid = incoming.associateBy { it.uid }

        val toInsert = mutableListOf<EventEntity>()
        val toUpdate = mutableListOf<EventEntity>()

        for (event in incoming) {
            val existing = localByUid[event.uid]
            when {
                existing == null -> toInsert.add(event.copy(dirty = false, isDeleted = false))
                existing.dirty -> {
                    // Локальные правки не затираем.
                }
                existing.etag != event.etag || existing.isDeleted ->
                    toUpdate.add(event.copy(id = existing.id, dirty = false, isDeleted = false))
            }
        }

        // Удаления с сервера доносим только при полной синхронизации.
        if (fullSync) {
            for (event in local) {
                if (!incomingByUid.containsKey(event.uid) && !event.isDeleted) {
                    toUpdate.add(event.copy(isDeleted = true, dirty = false))
                }
            }
        }

        db.withTransaction {
            toInsert.forEach { db.eventDao().insert(it) }
            toUpdate.forEach { db.eventDao().update(it) }
        }
    }

    companion object {
        private const val TAG = "CalDavSync"

        fun defaultWindowStart(): Long {
            val cal = Calendar.getInstance()
            cal.add(Calendar.MONTH, -1)
            return startOfDay(cal.timeInMillis)
        }

        fun defaultWindowEnd(): Long {
            val cal = Calendar.getInstance()
            cal.add(Calendar.MONTH, 3)
            return startOfDay(cal.timeInMillis)
        }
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

    /**
     * Немедленная синхронизация.
     * start/end = 0 → окно по умолчанию (месяц назад, три месяца вперёд).
     */
    fun syncNow(context: Context, accountId: String, start: Long = 0L, end: Long = 0L, force: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<CalDavSyncWorker>()
            .setInputData(
                workDataOf(
                    "account_id" to accountId,
                    "start" to start,
                    "end" to end,
                    "force" to force
                )
            )
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "caldav_now_$accountId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun rescheduleAll(context: Context) {
        val app = context.applicationContext
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch {
            try {
                val db = CalDavDatabase.get(app)
                db.accountDao().getEnabled().forEach { account ->
                    if (account.autoSync) schedulePeriodic(app, account)
                }
            } catch (e: Throwable) {
                LogStore.e("SyncScheduler", "reschedule failed", e)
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

private fun startOfDay(millis: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}