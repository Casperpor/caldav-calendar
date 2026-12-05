package com.example.caldavcalendar.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val serverUrl: String,
    val username: String,
    val password: String = "",
    val displayName: String = "",
    val isEnabled: Boolean = true,
    val autoSync: Boolean = true,
    val syncIntervalMinutes: Int = 15,
    val lastSyncAt: Long = 0L,
    val lastSyncResult: String = "",
    val lastSyncError: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun baseUrl(): String = serverUrl.trim().removeSuffix("/")
}

@Entity(
    tableName = "calendars",
    indices = [Index(value = ["accountId", "serverPath"], unique = true)]
)
data class CalendarEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val accountId: String,
    val serverPath: String,
    val displayName: String,
    val color: Int = 0xFF2196F3.toInt(),
    val ctag: String = "",
    val syncToken: String = "",
    val isVisible: Boolean = true,
    val isReadOnly: Boolean = false,
    val lastSyncedAt: Long = 0L
)

@Entity(
    tableName = "events",
    indices = [
        Index(value = ["calendarId", "startTime"]),
        Index(value = ["uid"], unique = true)
    ]
)
data class EventEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val calendarId: String,
    val accountId: String,
    val uid: String,
    val etag: String = "",
    val summary: String = "",
    val description: String = "",
    val location: String = "",
    val startTime: Long = 0L,
    val endTime: Long = 0L,
    val isAllDay: Boolean = false,
    val rrule: String = "",
    val status: String = "CONFIRMED",
    val sequence: Int = 0,
    val color: Int = 0xFF2196F3.toInt(),
    val isDeleted: Boolean = false,
    val dirty: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)