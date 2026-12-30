package com.otusfoss.calendar.feature.reminders

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.ReminderOpenActivity
import com.otusfoss.calendar.sample.SampleEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** How the system reaches reminders, and what a reminder looks like and opens. */
@RunWith(RobolectricTestRunner::class)
@Config(application = ReminderTestApplication::class)
class ReminderDeliveryTest {
    private val phone = ApplicationProvider.getApplicationContext<ReminderTestApplication>()
    private val review = SampleEvents.posterReview

    /** Lets the app do what it has queued, such as waiting for more changes before it looks. */
    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

    private fun broadcast(action: String) {
        phone.sendBroadcast(Intent(action).setPackage(phone.packageName))
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun anOpenAppFollowsEveryChange() {
        phone.clock.moveTo(14, "13:45")
        phone.have(review)
        settle()
        assertEquals(listOf("Poster design review"), phone.titles())

        phone.have()
        settle()
        assertEquals(emptyList<String>(), phone.titles())
    }

    @Test
    fun anAlarmShowsItsReminder() {
        phone.have(review)
        settle()
        val alarm = phone.reminderAlarms().first()

        phone.clock.moveTo(14, "13:45")
        shadowOf(phone.getSystemService(AlarmManager::class.java)).fireAlarm(alarm)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("Poster design review"), phone.titles())
    }

    @Test
    fun aRestartPlansTheAlarmsAgainAndShowsNothingAgain() {
        phone.clock.moveTo(14, "13:45")
        phone.have(review)
        phone.check()
        // A restart drops every notification and alarm.
        phone.clearNotifications()
        phone.getSystemService(AlarmManager::class.java).cancelAll()
        assertEquals(0, phone.reminderAlarms().size)

        broadcast(Intent.ACTION_BOOT_COMPLETED)
        assertEquals(october(14, "15:30"), phone.alarms().first())
        assertEquals(emptyList<String>(), phone.titles())
    }

    @Test
    fun aChangeOfTheTimeOrZoneAndAnUpdatePlanAgain() {
        listOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED)
            .forEachIndexed { index, action ->
                val later = review.copy(time = review.time.copy(start = october(14, "1${5 + index}:00")))
                phone.have(later.copy(time = later.time.copy(end = october(14, "23:00"))))
                broadcast(action)
                assertEquals(october(14, "1${4 + index}:45"), phone.alarms().first())
            }
    }

    @Test
    fun aLockedScreenShowsWhatTheDevicesSettingAllows() {
        phone.clock.moveTo(14, "13:45")
        phone.have(review)
        phone.check()
        val shown = phone.posted().single().notification
        assertEquals(Notification.VISIBILITY_PRIVATE, shown.visibility)
        assertEquals(
            "Reminder",
            shown.publicVersion.extras
                .getCharSequence(Notification.EXTRA_TITLE)
                .toString(),
        )
        assertNull(shown.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT))
        val channel = phone.getSystemService(NotificationManager::class.java).getNotificationChannel(shown.channelId)
        assertEquals("Reminders", channel.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
    }

    @Test
    fun tappingAReminderAsksForItsEventAndOpensCalendar() {
        phone.clock.moveTo(14, "13:45")
        phone.have(review)
        phone.check()
        val tap =
            shadowOf(
                phone
                    .posted()
                    .single()
                    .notification.contentIntent,
            ).savedIntent

        Robolectric.buildActivity(ReminderOpenActivity::class.java, tap).create()

        assertEquals(MainActivity::class.java.name, shadowOf(phone).nextStartedActivity.component?.className)
    }
}
