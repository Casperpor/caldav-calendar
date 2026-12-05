package com.example.caldavcalendar.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import com.example.caldavcalendar.model.AccountEntity
import com.example.caldavcalendar.model.CalendarEntity
import com.example.caldavcalendar.model.EventEntity
import kotlinx.coroutines.flow.Flow

@Database(
    entities = [AccountEntity::class, CalendarEntity::class, EventEntity::class],
    version = 1,
    exportSchema = false
)
abstract class CalDavDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun calendarDao(): CalendarDao
    abstract fun eventDao(): EventDao

    companion object {
        @Volatile
        private var INSTANCE: CalDavDatabase? = null

        fun get(context: Context): CalDavDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CalDavDatabase::class.java,
                    "caldav.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

@Dao
interface AccountDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: String): AccountEntity?

    @Query("SELECT * FROM accounts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE isEnabled = 1 ORDER BY createdAt DESC")
    suspend fun getEnabled(): List<AccountEntity>

    @Query("UPDATE accounts SET lastSyncAt = :time, lastSyncResult = :result, lastSyncError = :error WHERE id = :id")
    suspend fun updateSyncResult(id: String, time: Long, result: String, error: String)
}

@Dao
interface CalendarDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(calendar: CalendarEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(calendars: List<CalendarEntity>)

    @Update
    suspend fun update(calendar: CalendarEntity)

    @Query("DELETE FROM calendars WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM calendars WHERE accountId = :accountId")
    suspend fun deleteByAccountId(accountId: String)

    @Query("SELECT * FROM calendars WHERE id = :id")
    suspend fun getById(id: String): CalendarEntity?

    @Query("SELECT * FROM calendars WHERE accountId = :accountId ORDER BY displayName")
    fun observeByAccount(accountId: String): Flow<List<CalendarEntity>>

    @Query("SELECT * FROM calendars WHERE isVisible = 1 ORDER BY displayName")
    fun observeVisible(): Flow<List<CalendarEntity>>

    @Query("SELECT * FROM calendars WHERE accountId = :accountId")
    suspend fun getByAccount(accountId: String): List<CalendarEntity>

    @Query("SELECT * FROM calendars WHERE accountId = :accountId AND serverPath = :path")
    suspend fun getByAccountAndPath(accountId: String, path: String): CalendarEntity?

    @Query("UPDATE calendars SET ctag = :ctag, syncToken = :token, lastSyncedAt = :time WHERE id = :id")
    suspend fun updateSyncInfo(id: String, ctag: String, token: String, time: Long)

    @Query("UPDATE calendars SET isVisible = :visible WHERE id = :id")
    suspend fun setVisible(id: String, visible: Boolean)

    @Query("UPDATE calendars SET displayName = :name, color = :color WHERE id = :id")
    suspend fun updateAppearance(id: String, name: String, color: Int)
}

@Dao
interface EventDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: EventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<EventEntity>)

    @Update
    suspend fun update(event: EventEntity)

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM events WHERE calendarId = :calendarId")
    suspend fun deleteByCalendar(calendarId: String)

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun getById(id: String): EventEntity?

    @Query("SELECT * FROM events WHERE id = :id")
    fun observeById(id: String): Flow<EventEntity?>

    @Query("SELECT * FROM events WHERE uid = :uid")
    suspend fun getByUid(uid: String): EventEntity?

    @Query("""
        SELECT e.* FROM events e
        JOIN calendars c ON c.id = e.calendarId
        WHERE c.isVisible = 1 AND e.isDeleted = 0
          AND e.startTime < :end AND e.endTime > :start
        ORDER BY e.startTime
    """)
    fun observeInRange(start: Long, end: Long): Flow<List<EventEntity>>

    @Query("""
        SELECT e.* FROM events e
        JOIN calendars c ON c.id = e.calendarId
        WHERE c.isVisible = 1 AND e.isDeleted = 0
          AND e.startTime < :end AND e.endTime > :start
        ORDER BY e.startTime
    """)
    suspend fun getInRange(start: Long, end: Long): List<EventEntity>

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND isDeleted = 0 ORDER BY startTime")
    fun observeByCalendar(calendarId: String): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND isDeleted = 0 ORDER BY startTime")
    suspend fun getByCalendar(calendarId: String): List<EventEntity>

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND isDeleted = 0 AND startTime < :end AND endTime > :start ORDER BY startTime")
    suspend fun getCalendarInRange(calendarId: String, start: Long, end: Long): List<EventEntity>

    @Query("SELECT * FROM events WHERE accountId = :accountId AND dirty = 1")
    suspend fun getDirty(accountId: String): List<EventEntity>

    @Query("UPDATE events SET etag = :etag, dirty = 0, updatedAt = :time WHERE id = :id")
    suspend fun markSynced(id: String, etag: String, time: Long)

    @Query("UPDATE events SET isDeleted = 1, dirty = 1, updatedAt = :time WHERE id = :id")
    suspend fun markDeleted(id: String, time: Long)

    @Query("UPDATE events SET isDeleted = 0, dirty = 0, updatedAt = :time WHERE id = :id")
    suspend fun markRestored(id: String, time: Long)
}