package com.obey.app.data.calendar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** One upcoming entry from the device calendar. */
data class AgendaEvent(
    val title: String,
    val start: LocalDateTime,
    val allDay: Boolean,
)

/**
 * The next calendar event, read straight from the system provider.
 *
 * Deliberately offline: this is a ContentResolver query against the calendar
 * the user already syncs, so the launcher needs no account, no network and no
 * background job. It is also read-only — Obey never writes to the calendar.
 */
object Agenda {

    private const val WINDOW_HOURS = 24L

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * @return the soonest event starting within the next 24 hours, or null when
     *   permission is missing, nothing is scheduled, or the provider is absent.
     */
    suspend fun nextEvent(context: Context): AgendaEvent? = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext null

        val from = System.currentTimeMillis()
        val to = from + WINDOW_HOURS * 60 * 60 * 1000

        // Instances (not Events) so a repeating event resolves to its next
        // occurrence rather than the series' original start date.
        val uri = "${CalendarContract.Instances.CONTENT_URI}/$from/$to".toUri()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY,
        )

        // Hide events the user has already declined; they are noise.
        val selection = "${CalendarContract.Instances.SELF_ATTENDEE_STATUS} != " +
            CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED

        runCatching {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val title = cursor.getString(0)?.trim().orEmpty()
                    if (title.isEmpty()) continue // untitled holds are not worth a line
                    val beginMillis = cursor.getLong(1)
                    val allDay = cursor.getInt(2) == 1
                    return@use AgendaEvent(
                        title = title,
                        start = Instant.ofEpochMilli(beginMillis)
                            // All-day instances are stored at UTC midnight, so
                            // reading them in the local zone would shift the day.
                            .atZone(if (allDay) ZoneId.of("UTC") else ZoneId.systemDefault())
                            .toLocalDateTime(),
                        allDay = allDay,
                    )
                }
                null
            }
        }.getOrNull()
    }
}
