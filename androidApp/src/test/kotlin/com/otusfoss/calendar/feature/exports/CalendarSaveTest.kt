package com.otusfoss.calendar.feature.exports

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import com.otusfoss.calendar.AndroidCalendarSaver
import com.otusfoss.calendar.feature.exports.domain.ExportedFile
import com.otusfoss.calendar.feature.exports.domain.ExportedFileType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream

/** The system's save dialog, answered in its place. */
@RunWith(RobolectricTestRunner::class)
class CalendarSaveTest {
    private val controller = Robolectric.buildActivity(ComponentActivity::class.java)
    private val activity = controller.get()
    private val saver = AndroidCalendarSaver(activity).apply { attach(activity) }
    private val target = Uri.parse("content://files.test/Work.ics")

    private fun save(type: ExportedFileType): Deferred<Boolean?> {
        controller.setup()
        val file = ExportedFile("Work.ics", type, "events".encodeToByteArray())
        return CoroutineScope(Dispatchers.Unconfined).async { saver.save(file) }
    }

    private fun answer(uri: Uri?): Intent {
        val asked = shadowOf(activity).nextStartedActivityForResult
        val result = if (uri == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
        shadowOf(activity).receiveResult(asked.intent, result, uri?.let { Intent().setData(it) })
        return asked.intent
    }

    @Test
    fun theFileGoesWhereTheUserPicks() {
        val written = ByteArrayOutputStream()
        shadowOf(activity.contentResolver).registerOutputStream(target, written)

        val saved = save(ExportedFileType.Calendar)
        val dialog = answer(target)

        assertEquals("text/calendar", dialog.type)
        assertEquals("Work.ics", dialog.getStringExtra(Intent.EXTRA_TITLE))
        assertEquals(true, runBlocking { saved.await() })
        assertEquals("events", written.toString())
    }

    @Test
    fun anArchiveHasItsOwnTypeAndAClosedDialogSavesNothing() {
        val saved = save(ExportedFileType.Archive)

        assertEquals("application/zip", answer(uri = null).type)
        assertNull(runBlocking { saved.await() })
    }

    @Test
    fun aSaveWithoutAnActivityFails() {
        val file = ExportedFile("Work.ics", ExportedFileType.Calendar, ByteArray(0))

        assertEquals(false, runBlocking { AndroidCalendarSaver(activity).save(file) })
    }
}
