package com.otusfoss.calendar.feature.calendars

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsActions
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsContent
import com.otusfoss.calendar.feature.calendars.presentation.screens.CalendarsScreen
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.screenshot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Import and Export on the Calendars page: where each is offered, and what the export sheet picks. */
@RunWith(RobolectricTestRunner::class)
class CalendarFilesTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private var imports = 0
    private val exports = mutableListOf<List<CalendarKey>>()

    private val listed = CalendarsContent.Listed(SampleCalendars.accounts)
    private val empty = CalendarsContent.Empty(SampleCalendars.accounts.map { it.copy(calendars = emptyList()) })
    private val readOnly =
        SampleCalendars.accounts.first().copy(
            calendars = listOf(SampleCalendars.gallery.copy(access = CalendarAccess())),
            mayCreateCalendar = false,
        )

    private fun show(
        content: CalendarsContent,
        picksFiles: Boolean = true,
        savesFiles: Boolean = true,
    ) = compose.showInTheme {
        CalendarsScreen(
            content,
            CalendarsActions(
                onBack = {},
                onOpen = {},
                onShownChange = { _, _ -> },
                onCreate = { _, _ -> },
                onRetry = {},
                onAccounts = {},
                onImport = { imports += 1 }.takeIf { picksFiles },
                onExport = { calendars: List<CalendarKey> -> exports += calendars }.takeIf { savesFiles },
            ),
        )
    }

    /** The [main] button of the bar has its label for screen readers, and [words] beside it show theirs. */
    private fun assertBar(
        main: String?,
        vararg words: String,
    ) {
        assertEquals("the main button", listOfNotNull(main), shownOf { hasContentDescription(it) })
        assertEquals("the words", words.toList(), shownOf { hasText(it) and hasClickAction() })
    }

    private fun shownOf(matcher: (String) -> SemanticsMatcher): List<String> =
        listOf("New calendar", "Import", "Export")
            .filter { compose.onAllNodes(matcher(it)).fetchSemanticsNodes().isNotEmpty() }

    /** The action at the end of the sheet's header, which is drawn over the bar's word. */
    private fun sheetsExport() = compose.onAllNodes(hasText("Export") and hasClickAction()).onLast()

    private fun row(name: String) = compose.onNode(hasText(name) and isToggleable())

    @Test
    fun theBarImportsAndExportsBesideNewCalendar() {
        show(listed)
        assertBar("New calendar", "Import", "Export")

        compose.onNodeWithText("Import").performClick()
        assertEquals(1, imports)
    }

    @Test
    fun whatThePlatformCannotDoIsNotInTheBar() {
        show(listed, picksFiles = false)
        assertBar("New calendar", "Export")

        show(listed, savesFiles = false)
        assertBar("New calendar", "Import")
    }

    @Test
    fun withoutNewCalendarTheNextActionIsTheMainOne() {
        show(CalendarsContent.Listed(SampleCalendars.accounts.map { it.copy(mayCreateCalendar = false) }))
        assertBar("Import", "Export")

        compose.onNodeWithContentDescription("Import").performClick()
        assertEquals(1, imports)
    }

    @Test
    fun aCalendarTheUserMayOnlyReadCanBeExportedAlone() {
        show(CalendarsContent.Listed(listOf(readOnly)))
        assertBar("Export")

        compose.onNodeWithContentDescription("Export").performClick()
        sheetsExport().performClick()
        compose.waitForIdle()
        assertEquals(listOf(listOf(SampleCalendars.gallery.key)), exports)

        show(CalendarsContent.Listed(listOf(readOnly)), savesFiles = false)
        assertBar(main = null)
    }

    @Test
    fun thePageWithoutCalendarsOffersTheImport() {
        show(empty)
        compose.screenshot("calendars-none")
        assertBar("New calendar")

        compose.onNodeWithText("Import calendars").performClick()
        assertEquals(1, imports)
    }

    @Test
    fun withoutAnImportThePageSaysWhereCalendarsComeFrom() {
        val fixed = CalendarsContent.Empty(empty.accounts.map { it.copy(mayCreateCalendar = false) })
        listOf(fixed to null, empty to "New calendar").forEach { (content, main) ->
            show(content, picksFiles = content == fixed)

            compose.onNodeWithText("Calendars on your server show up here.").assertExists()
            compose.onNodeWithText("Import calendars").assertDoesNotExist()
            assertBar(main)
        }
    }

    @Test
    fun everyCalendarIsTickedUntilTheUserUnticksIt() {
        show(listed)
        compose.onNodeWithText("Export").performClick()
        compose.screenshot("export-calendars")
        listOf("Work", "Gallery", "Personal").forEach { row(it).assertIsOn() }

        row("Gallery").performClick()
        sheetsExport().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Export calendars").assertDoesNotExist()
        assertEquals(listOf(listOf(SampleCalendars.work.key, SampleCalendars.personal.key)), exports)
    }

    @Test
    fun exportIsOffWhileNothingIsTicked() {
        show(listed)
        compose.onNodeWithText("Export").performClick()

        compose.onNodeWithText("Clear").performClick()
        row("Work").assertIsOff()
        sheetsExport().assertIsNotEnabled()

        row("Work").performClick()
        sheetsExport().assertIsEnabled()
        assertEquals(emptyList<List<CalendarKey>>(), exports)
    }

    @Test
    fun aSecondTapOnClearClosesTheSheetWithoutAnExport() {
        show(listed)
        compose.onNodeWithText("Export").performClick()

        repeat(2) { compose.onNodeWithText("Clear").performClick() }
        compose.waitForIdle()

        compose.onNodeWithText("Export calendars").assertDoesNotExist()
        assertEquals(emptyList<List<CalendarKey>>(), exports)
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xxhdpi")
    fun aNarrowPhoneShowsEveryWordOfTheBar() {
        show(listed)

        compose.screenshot("calendars-narrow")
    }
}
