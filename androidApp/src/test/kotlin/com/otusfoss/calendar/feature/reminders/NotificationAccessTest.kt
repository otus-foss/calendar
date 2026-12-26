package com.otusfoss.calendar.feature.reminders

import android.Manifest
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.feature.reminders.domain.AskingEventRepository
import com.otusfoss.calendar.firstRunChoice
import com.otusfoss.calendar.reminderAskChoice
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.minutes

/** When the permission is asked for, and what the app knows of it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = ReminderTestApplication::class)
class NotificationAccessTest {
    /** Past the first run and without the permission, before the activity starts. */
    @get:Rule(order = 0)
    val device =
        object : ExternalResource() {
            override fun before() {
                val phone = ApplicationProvider.getApplicationContext<ReminderTestApplication>()
                phone.firstRunChoice().write("true")
                shadowOf(phone).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val phone get() = ApplicationProvider.getApplicationContext<ReminderTestApplication>()

    private val draft =
        EventDraft(calendar = SampleCalendars.work.key, time = EventTime.wholeDays(SampleEvents.day(16)))

    private fun save(draft: EventDraft) {
        compose.runOnUiThread {
            val events = AskingEventRepository(phone.events, phone.services.notifications::ask)
            runBlocking { events.save(draft) }
        }
        compose.waitForIdle()
    }

    private fun asked() = shadowOf(compose.activity).lastRequestedPermission

    @Test
    fun openingTheAppAsksNothing() {
        compose.waitForIdle()
        assertNull(asked())
        assertEquals(true, phone.services.notifications.off.value)
    }

    @Test
    fun theFirstEventSavedWithAReminderAsks() {
        save(draft)
        assertNull(asked())

        save(draft.copy(reminders = listOf(15.minutes)))
        assertArrayEquals(arrayOf(Manifest.permission.POST_NOTIFICATIONS), asked().requestedPermissions)
        assertEquals("true", phone.reminderAskChoice().read())
    }

    @Test
    fun theSettingsTextFollowsThePermission() {
        compose.waitForIdle()
        shadowOf(phone).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertEquals(false, phone.services.notifications.off.value)
    }
}
