package com.obey.app.notification

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.obey.app.R
import com.obey.app.reader.ReaderActivity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Channel setup and notification building. */
object VerseNotifications {

    const val CHANNEL_ID = "daily_verse"
    private const val TAG = "VerseNotifications"

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_daily_verse),
            // DEFAULT importance so it appears in the tray, but silent: a verse
            // is not an alert and should never interrupt.
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_daily_verse_desc)
            setSound(null, null)
            enableVibration(false)
        }
        context.getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(channel)
    }

    /**
     * BigTextStyle so the whole verse expands in the tray.
     * No image, no branding, no truncation.
     */
    fun build(
        context: Context,
        verseId: String,
        reference: String,
        text: String,
        bookNumber: Int,
        chapter: Int,
        verse: Int,
    ) = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(reference)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(openReaderIntent(context, bookNumber, chapter, verse))
        .addAction(
            0,
            context.getString(R.string.verse_action_save),
            saveActionIntent(context, verseId, bookNumber, chapter, verse),
        )
        .addAction(
            0,
            context.getString(R.string.notif_action_read_chapter),
            openReaderIntent(context, bookNumber, chapter, verse),
        )
        .setAutoCancel(true)
        .setSilent(true)
        .build()

    private fun openReaderIntent(
        context: Context,
        bookNumber: Int,
        chapter: Int,
        verse: Int,
    ): PendingIntent {
        val intent = ReaderActivity.intent(context, bookNumber, chapter, verse)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            requestCodeFor(bookNumber, chapter, verse),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun saveActionIntent(
        context: Context,
        verseId: String,
        bookNumber: Int,
        chapter: Int,
        verse: Int,
    ): PendingIntent {
        val intent = Intent(context, VerseActionReceiver::class.java).apply {
            action = VerseActionReceiver.ACTION_SAVE
            putExtra(VerseActionReceiver.EXTRA_VERSE_ID, verseId)
            putExtra(VerseActionReceiver.EXTRA_BOOK, bookNumber)
            putExtra(VerseActionReceiver.EXTRA_CHAPTER, chapter)
            putExtra(VerseActionReceiver.EXTRA_VERSE, verse)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(bookNumber, chapter, verse) + 1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Distinct per verse, so two notifications don't share a PendingIntent. */
    private fun requestCodeFor(bookNumber: Int, chapter: Int, verse: Int): Int =
        ((bookNumber * 1_000 + chapter) * 1_000 + verse) * 2

    fun show(context: Context, id: Int, notification: android.app.Notification) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Log.i(TAG, "notifications disabled by the user; nothing shown")
            return
        }
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
            .onFailure { Log.w(TAG, "notify failed", it) }
    }
}

/**
 * Works out when each daily delivery should next fire.
 *
 * Pure date maths, split out so it can be unit tested without AlarmManager.
 */
object NotificationSchedule {

    /**
     * Next occurrence of [minuteOfDay] strictly after [from].
     * Rolls to tomorrow when today's slot has already passed.
     */
    fun nextOccurrence(minuteOfDay: Int, from: LocalDateTime): LocalDateTime {
        val today = from.toLocalDate().atTime(LocalTime.of(minuteOfDay / 60, minuteOfDay % 60))
        return if (today.isAfter(from)) today else today.plusDays(1)
    }

    fun nextOccurrenceMillis(
        minuteOfDay: Int,
        from: LocalDateTime,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long = nextOccurrence(minuteOfDay, from).atZone(zone).toInstant().toEpochMilli()

    /** Stable per-slot request code so re-arming replaces rather than duplicates. */
    fun requestCode(minuteOfDay: Int): Int = 10_000 + minuteOfDay

    fun todayEpochDay(from: LocalDateTime): Long = from.toLocalDate().toEpochDay()

    @Suppress("unused")
    fun asLocalDate(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)
}

/**
 * Arms and re-arms the daily verse alarms.
 *
 * Uses setExactAndAllowWhileIdle so a verse lands at the minute the user chose
 * even in Doze. NOTE: exact alarms are a restricted capability. On API 31+ the
 * app must hold SCHEDULE_EXACT_ALARM, and on API 33+ the user must grant it;
 * a daily reminder is not an alarm-clock app, so USE_EXACT_ALARM is deliberately
 * NOT declared. When the permission is absent we fall back to
 * setAndAllowWhileIdle, which is inexact but still delivers -- a verse arriving
 * a few minutes late is far better than not arriving at all.
 */
class VerseAlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }

    fun scheduleAll(minutes: List<Int>, from: LocalDateTime = LocalDateTime.now()) {
        val manager = alarmManager ?: return
        cancelAll(minutes)

        for (minuteOfDay in minutes) {
            val triggerAt = NotificationSchedule.nextOccurrenceMillis(minuteOfDay, from)
            val pending = pendingIntentFor(minuteOfDay)

            runCatching {
                if (canScheduleExact()) {
                    manager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, triggerAt, pending,
                    )
                } else {
                    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                }
            }.onFailure {
                // SecurityException here means exact-alarm access was revoked
                // between the check and the call; degrade rather than crash.
                runCatching {
                    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                }
            }
        }
    }

    fun cancelAll(minutes: List<Int>) {
        val manager = alarmManager ?: return
        for (minuteOfDay in minutes) manager.cancel(pendingIntentFor(minuteOfDay))
    }

    private fun pendingIntentFor(minuteOfDay: Int): PendingIntent {
        val intent = Intent(context, VerseAlarmReceiver::class.java).apply {
            action = VerseAlarmReceiver.ACTION_FIRE
            putExtra(VerseAlarmReceiver.EXTRA_MINUTE_OF_DAY, minuteOfDay)
        }
        return PendingIntent.getBroadcast(
            context,
            NotificationSchedule.requestCode(minuteOfDay),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
