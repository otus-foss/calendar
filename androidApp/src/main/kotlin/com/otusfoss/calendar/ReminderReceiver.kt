package com.otusfoss.calendar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch

/** The action of the reminders' own alarms. */
internal const val ACTION_REMIND = "com.otusfoss.calendar.action.REMIND"

private val ACTIONS =
    setOf(
        ACTION_REMIND,
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
    )

/**
 * Runs the reminders again when one of their alarms goes off, and after what loses or moves alarms:
 * a restart, an update of the app, a change of the time or zone, or of the right to set exact ones.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action !in ACTIONS) return
        val services = (context.applicationContext as OtusCalendarApplication).services
        val reminders = services.reminders ?: return
        // Keeps the process and the alarm's wake lock until the notification is up.
        val done = goAsync()
        services.work.launch {
            try {
                reminders.check()
            } finally {
                done.finish()
            }
        }
    }
}
