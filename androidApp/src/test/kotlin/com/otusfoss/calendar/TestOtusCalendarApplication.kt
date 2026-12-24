package com.otusfoss.calendar

import android.os.Looper
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf
import kotlin.time.Duration.Companion.milliseconds

/**
 * The application Robolectric runs in place of [OtusCalendarApplication], which it finds by the
 * `Test` prefix.
 */
open class TestOtusCalendarApplication : OtusCalendarApplication() {
    /**
     * Robolectric calls this after each test, before it takes the app away. Work still running
     * then would fail, and the failure would land in the next test.
     */
    override fun onTerminate() {
        val work = services.work.coroutineContext.job
        work.cancel()
        // The work ends on the main thread, which this holds, so its looper runs here.
        runBlocking {
            while (!work.isCompleted) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(1.milliseconds)
            }
        }
        super.onTerminate()
    }
}
