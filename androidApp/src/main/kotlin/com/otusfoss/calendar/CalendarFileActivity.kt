package com.otusfoss.calendar

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.os.Bundle

/**
 * Takes a calendar file from another app and brings Calendar to the front with the import sheet.
 * Nothing is imported until the user says so there.
 */
class CalendarFileActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OtusCalendarApplication
        // A path would let another app name a file that only Calendar can read.
        val file = intent.data?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }
        // The right to read the file ends with this activity, so the one that stays gets it too.
        startActivity(
            Intent(this, MainActivity::class.java)
                .setData(file)
                .addFlags(IN_PLACE or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        if (file != null) app.services.imports.open { listOf(app.calendarFiles.read(file)) }
        finish()
    }
}
