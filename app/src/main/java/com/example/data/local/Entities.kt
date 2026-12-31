package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object SyncAction {
    const val SYNCED = "SYNCED"
    const val CREATE = "CREATE"
    const val UPDATE = "UPDATE"
    const val DELETE = "DELETE"
}

@Entity(tableName = "caldav_accounts")
data class CalDavAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val serverUrl: String,
    val username: String,
    val encryptedPassword: String,
    val principalUrl: String? = null,
    val calendarHomeUrl: String? = null,
    val allowInsecureHttp: Boolean = false,
    val lastSyncedAt: Long? = null,
    val lastError: String? = null
)

@Entity(
    tableName = "calendars",
    foreignKeys = [
        ForeignKey(
            entity = CalDavAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("accountId")]
)
data class CalendarEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long? = null,
    val name: String,
    val colorHex: Long,
    val isVisible: Boolean = true,
    val calDavUrl: String? = null,
    val cTag: String? = null,
    val isReadOnly: Boolean = false
)

@Entity(
    tableName = "events",
    foreignKeys = [
        ForeignKey(
            entity = CalendarEntity::class,
            parentColumns = ["id"],
            childColumns = ["calendarId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("calendarId"), Index(value = ["calendarId", "uid"], unique = true)]
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val calendarId: Long,
    val uid: String,
    val title: String,
    val location: String = "",
    val description: String = "",
    val startMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean = false,
    val recurrenceRule: String = "",
    val exDates: String = "",
    val reminderMinutes: Int? = null,
    val calDavHref: String? = null,
    val etag: String? = null,
    val pendingSyncAction: String = SyncAction.SYNCED,
    val updatedAt: Long = System.currentTimeMillis()
)
