package com.otusfoss.calendar.core

import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import com.otusfoss.calendar.MainActivity
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter

/** Shows [content] in place of the app, in [theme], with dates as the designs write them: day first. */
internal fun AndroidComposeTestRule<*, MainActivity>.showInTheme(
    theme: ThemeBase = ThemeBase.Otus,
    content: @Composable () -> Unit,
) {
    val dates = DateFormatter(DateFormatPreference.DayMonthYearDots, "de-CH")
    runOnUiThread {
        activity.setContent {
            OtusTheme(ThemeChoice(theme).palette) {
                CompositionLocalProvider(LocalDateFormatter provides dates, content = content)
            }
        }
    }
    waitForIdle()
}

/** Shows [sheet] until it calls its `close`, as a page that holds whether the sheet is open does. */
internal fun AndroidComposeTestRule<*, MainActivity>.showSheet(
    theme: ThemeBase = ThemeBase.Otus,
    sheet: @Composable (close: () -> Unit) -> Unit,
) {
    // Made anew on each call: state the composition remembers would stay closed when a test shows the sheet again.
    val open = mutableStateOf(true)
    showInTheme(theme) { if (open.value) sheet { open.value = false } }
}
