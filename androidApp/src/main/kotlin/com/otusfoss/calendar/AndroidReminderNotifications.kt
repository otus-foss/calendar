package com.otusfoss.calendar

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.reminders.domain.Reminder
import com.otusfoss.calendar.feature.reminders.domain.ReminderNotifications
import com.otusfoss.calendar.feature.reminders.domain.occurrenceKeyOf
import com.otusfoss.calendar.feature.reminders.domain.tag
import com.otusfoss.calendar.feature.reminders.presentation.formatReminderTime
import com.otusfoss.core.dateformat.DateFormatter
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import com.otusfoss.core.designsystem.R as DesignR

/**
 * Reminders as notifications on the one channel "Reminders": the event's title, its time, and its
 * place. On a locked screen the device's setting decides whether one shows in full or only as
 * "Reminder". Tapping one opens its event, and it goes when the event ends.
 */
class AndroidReminderNotifications(
    context: Context,
    private val clock: DeviceClock = DeviceClock(),
    private val dates: () -> DateFormatter = { DateFormatter() },
) : ReminderNotifications {
    private val context = context.applicationContext
    private val manager = NotificationManagerCompat.from(this.context)

    fun createChannel() {
        manager.createNotificationChannel(
            NotificationChannelCompat
                .Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(context.getString(R.string.notification_channel_reminders))
                .build(),
        )
    }

    /** Not when the permission is missing, notifications are off, or the user turned the channel off. */
    override val allowed: Boolean
        get() =
            permitted() &&
                manager.areNotificationsEnabled() &&
                manager.getNotificationChannelCompat(CHANNEL)?.importance != NotificationManagerCompat.IMPORTANCE_NONE

    override fun showing(): Set<OccurrenceKey> =
        posted()
            .flatMap {
                listOfNotNull(it.tag) +
                    it.notification.extras
                        .getStringArray(EXTRA_COPIES)
                        .orEmpty()
            }.mapNotNull(::occurrenceKeyOf)
            .toSet()

    override fun show(
        reminder: Reminder,
        silent: Boolean,
    ) {
        val tag = reminder.occurrence.key.tag
        // A silent one under a new tag, as when another copy takes over, must not sound either.
        val takesOver = silent && posted().none { it.tag == tag }
        try {
            manager.notify(tag, REMINDER_ID, notification(reminder, silent, takesOver))
        } catch (_: SecurityException) {
            // The user took the permission away after [allowed] was read.
        }
    }

    override fun remove(key: OccurrenceKey) = manager.cancel(key.tag, REMINDER_ID)

    private fun posted() = manager.activeNotifications.filter { it.id == REMINDER_ID }

    /** From Android 13 on, posting needs the user's permission. */
    private fun permitted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun notification(
        reminder: Reminder,
        silent: Boolean,
        takesOver: Boolean,
    ): Notification {
        val occurrence = reminder.occurrence
        val zone = clock.zone()
        val time = dates().formatReminderTime(occurrence.time, reminder.at.toLocalDateTime(zone).date)
        val lines = listOfNotNull(time, occurrence.place?.takeIf { it.isNotBlank() })
        return builder()
            .setContentTitle(occurrence.shownTitle)
            .setContentText(lines.joinToString(" · "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(context.openReminder(occurrence.key))
            .setWhen(
                occurrence.time.start
                    .toInstant(zone)
                    .toEpochMilliseconds(),
            )
            // A whole day starts at midnight, which would read as a time.
            .setShowWhen(!occurrence.time.allDay)
            .setTimeoutAfter((reminder.ends - clock.clock.now()).inWholeMilliseconds)
            .setOnlyAlertOnce(silent)
            .setSilent(takesOver)
            .setAutoCancel(true)
            .addExtras(Bundle().apply { putStringArray(EXTRA_COPIES, reminder.copies.map { it.tag }.toTypedArray()) })
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(builder().setContentTitle(context.getString(R.string.notification_reminder)).build())
            .build()
    }

    private fun builder() =
        NotificationCompat
            .Builder(context, CHANNEL)
            .setSmallIcon(DesignR.drawable.otus_calendar_status_icon)
            .setCategory(NotificationCompat.CATEGORY_EVENT)

    private companion object {
        const val CHANNEL = "reminders"
        const val REMINDER_ID = 1

        /** The keys a notification also stands for, so it is known when one of them takes over. */
        const val EXTRA_COPIES = "com.otusfoss.calendar.extra.COPIES"
    }
}

/** Names the event in the intent's data, as Android tells PendingIntents apart by data, not extras. */
private const val REMINDER_SCHEME = "otusfoss-reminder"

/** Opens Calendar on the event of [key], through [ReminderOpenActivity]. */
private fun Context.openReminder(key: OccurrenceKey): PendingIntent =
    PendingIntent.getActivity(
        this,
        0,
        Intent(this, ReminderOpenActivity::class.java)
            .setData(Uri.fromParts(REMINDER_SCHEME, key.tag, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
