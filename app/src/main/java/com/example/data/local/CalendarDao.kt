package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CalendarDao {

    // Accounts
    @Query("SELECT * FROM caldav_accounts ORDER BY displayName ASC")
    fun observeAccounts(): Flow<List<CalDavAccountEntity>>

    @Query("SELECT * FROM caldav_accounts")
    suspend fun getAllAccounts(): List<CalDavAccountEntity>

    @Query("SELECT * FROM caldav_accounts WHERE id = :id")
    suspend fun getAccountById(id: Long): CalDavAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(account: CalDavAccountEntity): Long

    @Update
    suspend fun updateAccount(account: CalDavAccountEntity)

    @Query("DELETE FROM caldav_accounts WHERE id = :accountId")
    suspend fun deleteAccountById(accountId: Long)

    // Calendars
    @Query("SELECT * FROM calendars ORDER BY accountId IS NOT NULL, name ASC")
    fun observeCalendars(): Flow<List<CalendarEntity>>

    @Query("SELECT * FROM calendars")
    suspend fun getAllCalendars(): List<CalendarEntity>

    @Query("SELECT * FROM calendars WHERE accountId = :accountId")
    suspend fun getCalendarsByAccount(accountId: Long): List<CalendarEntity>

    @Query("SELECT * FROM calendars WHERE id = :id")
    suspend fun getCalendarById(id: Long): CalendarEntity?

    @Query("SELECT * FROM calendars WHERE calDavUrl = :url LIMIT 1")
    suspend fun getCalendarByUrl(url: String): CalendarEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCalendar(calendar: CalendarEntity): Long

    @Update
    suspend fun updateCalendar(calendar: CalendarEntity)

    @Query("UPDATE calendars SET isVisible = :visible WHERE id = :calendarId")
    suspend fun setCalendarVisibility(calendarId: Long, visible: Boolean)

    @Query("DELETE FROM calendars WHERE id = :calendarId")
    suspend fun deleteCalendarById(calendarId: Long)

    // Events
    @Query(
        """
        SELECT e.* FROM events e
        INNER JOIN calendars c ON e.calendarId = c.id
        WHERE c.isVisible = 1 AND e.pendingSyncAction != 'DELETE'
        ORDER BY e.isAllDay DESC, e.startMillis ASC
        """
    )
    fun observeVisibleEvents(): Flow<List<EventEntity>>

    @Query(
        """
        SELECT e.* FROM events e
        INNER JOIN calendars c ON e.calendarId = c.id
        WHERE c.isVisible = 1 AND e.pendingSyncAction != 'DELETE'
        ORDER BY e.isAllDay DESC, e.startMillis ASC
        """
    )
    suspend fun getVisibleEventsOnce(): List<EventEntity>

    @Query(
        """
        SELECT e.* FROM events e
        WHERE e.pendingSyncAction != 'DELETE' AND e.reminderMinutes IS NOT NULL
        """
    )
    suspend fun getAllEventsWithReminders(): List<EventEntity>

    @Query(
        """
        SELECT e.* FROM events e
        INNER JOIN calendars c ON e.calendarId = c.id
        WHERE c.isVisible = 1 AND e.pendingSyncAction != 'DELETE' AND e.reminderMinutes IS NOT NULL
        """
    )
    suspend fun getVisibleEventsWithReminders(): List<EventEntity>

    @Query("SELECT * FROM events WHERE calendarId = :calendarId")
    suspend fun getEventsForCalendar(calendarId: Long): List<EventEntity>

    @Query("SELECT * FROM events WHERE id = :eventId LIMIT 1")
    suspend fun getEventById(eventId: Long): EventEntity?

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND uid = :uid LIMIT 1")
    suspend fun getEventByUid(calendarId: Long, uid: String): EventEntity?

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND calDavHref = :href LIMIT 1")
    suspend fun getEventByHref(calendarId: Long, href: String): EventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: EventEntity): Long

    @Update
    suspend fun updateEvent(event: EventEntity)

    @Query("DELETE FROM events WHERE id = :eventId")
    suspend fun deleteEventById(eventId: Long)
}
