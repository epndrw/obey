package com.obey.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.obey.app.ObeyApplication
import com.obey.app.verse.VerseSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Fires at each scheduled time: picks a verse, posts it, and re-arms.
 *
 * Re-arming here (rather than relying on a repeating alarm) is what makes
 * setExactAndAllowWhileIdle work as a daily schedule -- exact alarms are
 * one-shot by design.
 */
class VerseAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val minuteOfDay = intent.getIntExtra(EXTRA_MINUTE_OF_DAY, -1)

        val pending = goAsync()
        val app = context.applicationContext as? ObeyApplication
        if (app == null) {
            pending.finish()
            return
        }

        receiverScope.launch {
            try {
                val container = app.container
                val settings = container.settingsRepository

                if (settings.notificationsEnabled.first()) {
                    // Same selector, surface=NOTIFICATION, so tray verses respect
                    // the same cooldown as the home screen.
                    val verse = container.verseRepository.currentVerse(VerseSurface.NOTIFICATION)
                    if (verse != null) {
                        val ref = container.verseRepository.referenceOf(verse.verseId)
                        if (ref != null) {
                            VerseNotifications.ensureChannel(context)
                            VerseNotifications.show(
                                context,
                                id = NOTIFICATION_ID,
                                notification = VerseNotifications.build(
                                    context = context,
                                    verseId = verse.verseId,
                                    reference = verse.reference,
                                    text = verse.fullText,
                                    bookNumber = ref.bookNumber,
                                    chapter = ref.chapter,
                                    verse = ref.verse,
                                ),
                            )
                        }
                    }
                }

                // Always re-arm, even if this delivery was skipped, or the
                // schedule would silently stop after one disabled day.
                val times = settings.notificationTimes.first()
                VerseAlarmScheduler(context).scheduleAll(times, LocalDateTime.now())
            } catch (error: Throwable) {
                Log.e(TAG, "alarm handling failed for minute $minuteOfDay", error)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.obey.app.action.FIRE_VERSE"
        const val EXTRA_MINUTE_OF_DAY = "minute_of_day"
        const val NOTIFICATION_ID = 1001
        private const val TAG = "VerseAlarmReceiver"
    }
}

/**
 * Re-arms after a reboot.
 *
 * Alarms do not survive a restart, so without this the schedule would silently
 * die the first time the phone is rebooted.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pending = goAsync()
        val app = context.applicationContext as? ObeyApplication
        if (app == null) {
            pending.finish()
            return
        }

        receiverScope.launch {
            try {
                val settings = app.container.settingsRepository
                if (settings.notificationsEnabled.first()) {
                    val times = settings.notificationTimes.first()
                    VerseNotifications.ensureChannel(context)
                    VerseAlarmScheduler(context).scheduleAll(times, LocalDateTime.now())
                }
                MaintenanceWorker.enqueue(context)
            } catch (error: Throwable) {
                Log.e(TAG, "boot re-arm failed", error)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}

/** Handles the "Save" action from the notification without opening the app. */
class VerseActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SAVE) return

        val verseId = intent.getStringExtra(EXTRA_VERSE_ID) ?: return
        val book = intent.getIntExtra(EXTRA_BOOK, 0)
        val chapter = intent.getIntExtra(EXTRA_CHAPTER, 0)
        val verse = intent.getIntExtra(EXTRA_VERSE, 0)

        val pending = goAsync()
        val app = context.applicationContext as? ObeyApplication
        if (app == null) {
            pending.finish()
            return
        }

        receiverScope.launch {
            try {
                app.container.readerRepository.save(verseId, book, chapter, verse, verse)
            } catch (error: Throwable) {
                Log.e(TAG, "save from notification failed", error)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SAVE = "com.obey.app.action.SAVE_VERSE"
        const val EXTRA_VERSE_ID = "verse_id"
        const val EXTRA_BOOK = "book"
        const val EXTRA_CHAPTER = "chapter"
        const val EXTRA_VERSE = "verse"
        private const val TAG = "VerseActionReceiver"
    }
}
