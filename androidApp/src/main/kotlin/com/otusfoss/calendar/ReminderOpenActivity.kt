package com.otusfoss.calendar

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.otusfoss.calendar.feature.reminders.domain.occurrenceKeyOf

/**
 * Opens Calendar on the event of a tapped reminder, then brings it to the front. It is not
 * exported, so only Calendar's own reminders reach it: other apps can start the exported
 * [MainActivity] and must not choose what it shows.
 */
class ReminderOpenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requests = (application as OtusCalendarApplication).services.requests
        intent.data
            ?.schemeSpecificPart
            ?.let(::occurrenceKeyOf)
            ?.let(requests::openEvent)
        // Reuses the running activity, so its pages stay, and starts one when there is none.
        startActivity(Intent(this, MainActivity::class.java).addFlags(IN_PLACE))
        finish()
    }

    private companion object {
        const val IN_PLACE =
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
}
