package com.otusfoss.calendar.feature.reminders

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.ReminderOpenActivity
import com.otusfoss.calendar.chevronBack
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.feature.reminders.domain.occurrenceKeyOf
import com.otusfoss.calendar.firstRunChoice
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.waitForNode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.minutes

@RunWith(RobolectricTestRunner::class)
@Config(application = ReminderTestApplication::class)
class ReminderTapTest {
    /** Runs before the activity starts, so the app opens past the first run. */
    @get:Rule(order = 0)
    val firstRunDone =
        object : ExternalResource() {
            override fun before() {
                ApplicationProvider.getApplicationContext<ReminderTestApplication>().firstRunChoice().write("true")
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun eachOfTwoRemindersOpensItsOwnEventOverTheSchedule() {
        val phone = ApplicationProvider.getApplicationContext<ReminderTestApplication>()
        val review = SampleEvents.posterReview
        val proofs = SampleEvents.proofs
        compose.waitForNode(hasContentDescription("New event"))
        compose.runOnUiThread {
            phone.clock.moveTo(14, "13:45")
            phone.have(review, proofs)
            // 11:00 the next day, so that both are due now.
            phone.remind(proofs, listOf((21 * 60 + 15).minutes))
            phone.check()
        }

        for (occurrence in listOf(proofs, review)) {
            compose.runOnUiThread { tap(phone, occurrence) }

            compose.onNodeWithText("Event").assertIsDisplayed()
            compose.chevronBack()
            compose.onNodeWithContentDescription("New event").assertIsDisplayed()
        }
    }

    /** Taps the notification of [occurrence], which must ask for that event and no other. */
    private fun tap(
        phone: ReminderTestApplication,
        occurrence: Occurrence,
    ) {
        val posted = phone.posted().single { it.title == occurrence.title }
        val tapped = shadowOf(posted.notification.contentIntent).savedIntent
        assertEquals(occurrence.key, occurrenceKeyOf(checkNotNull(tapped.data).schemeSpecificPart))
        Robolectric.buildActivity(ReminderOpenActivity::class.java, tapped).create()
    }
}
