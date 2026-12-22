package com.otusfoss.calendar

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.otusfoss.calendar.feature.reminders.domain.ALARM_LIMIT
import com.otusfoss.calendar.feature.reminders.domain.ReminderAlarms
import kotlin.time.Instant

/**
 * The device's alarms for reminders, exact where the device allows it and a few minutes late where
 * not. An alarm carries nothing and only wakes [ReminderReceiver], which reads the events again, so
 * the alarm of a moved or deleted event shows nothing wrong.
 */
class AndroidReminderAlarms(
    context: Context,
) : ReminderAlarms {
    private val context = context.applicationContext
    private val manager = this.context.getSystemService(AlarmManager::class.java)

    override fun set(times: List<Instant>) {
        repeat(ALARM_LIMIT) { slot ->
            val time = times.getOrNull(slot)
            if (time == null) cancel(slot) else wake(slot, time.toEpochMilliseconds())
        }
    }

    private fun wake(
        slot: Int,
        atMillis: Long,
    ) {
        val alarm = checkNotNull(alarm(slot, PendingIntent.FLAG_UPDATE_CURRENT))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, alarm)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, alarm)
        }
    }

    private fun cancel(slot: Int) {
        alarm(slot, PendingIntent.FLAG_NO_CREATE)?.let { manager.cancel(it) }
    }

    /** The alarm in [slot]. The request code alone tells the slots apart. */
    private fun alarm(
        slot: Int,
        flag: Int,
    ): PendingIntent? =
        PendingIntent.getBroadcast(
            context,
            slot,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND),
            flag or PendingIntent.FLAG_IMMUTABLE,
        )
}
