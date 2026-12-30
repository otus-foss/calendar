package com.otusfoss.calendar.feature.imports

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.showSheet
import com.otusfoss.calendar.feature.imports.domain.CalendarFile
import com.otusfoss.calendar.feature.imports.domain.ImportTarget
import com.otusfoss.calendar.feature.imports.domain.PlannedFile
import com.otusfoss.calendar.feature.imports.presentation.ImportActions
import com.otusfoss.calendar.feature.imports.presentation.ImportDraft
import com.otusfoss.calendar.feature.imports.presentation.components.ImportSheet
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImportSheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private var imported: Pair<AccountKey, List<PlannedFile>>? = null
    private val family = calendarFile("Family", 412)
    private val work = calendarFile("Work", 1284)
    private val birthdays = calendarFile("Birthdays", 58)
    private val workKnown = work.events.take(36).map { it.uid }

    private fun show(
        files: List<CalendarFile> = listOf(family, work, birthdays),
        accounts: List<CalendarAccount> = SampleCalendars.accounts,
        known: Map<AccountKey, Collection<String>> = mapOf(SampleCalendars.studio to workKnown),
        theme: ThemeBase = ThemeBase.Otus,
    ) {
        val draft = ImportDraft(files)
        compose.showSheet(theme) { close ->
            val actions = ImportActions({ known[it].orEmpty().toSet() }, { key, plan -> imported = key to plan }, close)
            ImportSheet(draft, accounts, initial = null, actions)
        }
    }

    private fun choose(
        row: String,
        option: String,
    ) {
        compose.onNodeWithText(row).performClick()
        compose.onNode(hasText(option) and isSelectable()).performClick()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
    }

    @Test
    fun eachCalendarGoesWhereTheUserSends() {
        show()
        choose("Birthdays", "Don't import")
        compose.onNodeWithText("Work").performClick()
        compose.screenshot("import-target")
        compose.onNodeWithText("Gallery").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.screenshot("import")

        compose.onNodeWithText("Import").performClick()
        compose.waitForIdle()

        val (account, files) = requireNotNull(imported)
        assertEquals(SampleCalendars.studio, account)
        assertEquals(
            listOf(
                ImportTarget.NewCalendar,
                ImportTarget.Existing(SampleCalendars.gallery.key),
                ImportTarget.Nowhere,
            ),
            files.map { it.target },
        )
        assertEquals(1248, files[1].fresh.size)
    }

    @Test
    fun anotherAccountHasItsOwnCalendarsAndEvents() {
        show()
        choose("Family", "Gallery")
        choose("Account", "Home")

        compose.onNodeWithText("36 already here", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Import").performClick()
        compose.waitForIdle()

        assertEquals(SampleCalendars.home, imported?.first)
        assertEquals(List(3) { ImportTarget.NewCalendar }, imported?.second?.map { it.target })
    }

    @Test
    fun anImportWaitsForAnotherChoiceOnceItsAccountTakesNoEvents() {
        val (studio, home) = SampleCalendars.accounts
        val accounts = mutableStateOf(listOf(studio, home))
        val draft = ImportDraft(listOf(family))
        compose.showSheet { close ->
            val actions = ImportActions({ emptySet() }, { key, plan -> imported = key to plan }, close)
            ImportSheet(draft, accounts.value, initial = home.key, actions)
        }
        compose.runOnIdle { accounts.value = listOf(studio) }

        compose.onNodeWithText("Import").performClick()
        compose.waitForIdle()
        assertNull(imported)

        // Its row waits for the account too, so it asks for one.
        choose("Family", "Studio")
        compose.onNodeWithText("Import").performClick()
        compose.waitForIdle()
        assertEquals(studio.key, imported?.first)
    }

    @Test
    fun aFileWaitsForAnotherChoiceOnceItsCalendarTakesNoEvents() {
        val studio = SampleCalendars.accounts.first()
        val accounts = mutableStateOf(listOf(studio))
        val draft = ImportDraft(listOf(family, work))
        compose.showSheet { close ->
            val actions = ImportActions({ emptySet() }, { key, plan -> imported = key to plan }, close)
            ImportSheet(draft, accounts.value, initial = null, actions)
        }
        choose("Family", "Gallery")
        compose.runOnIdle {
            accounts.value = listOf(studio.copy(calendars = studio.calendars - SampleCalendars.gallery))
        }

        compose.onNodeWithText("Import").performClick()
        compose.waitForIdle()
        assertNull(imported)

        choose("Family", "New calendar")
        compose.onNodeWithText("Import").performClick()
        compose.waitForIdle()
        assertEquals(List(2) { ImportTarget.NewCalendar }, imported?.second?.map { it.target })
    }

    @Test
    fun nothingNewLeavesNothingToImport() {
        val known = mapOf(SampleCalendars.studio to family.events.map { it.uid })
        show(listOf(family), SampleCalendars.accounts.take(1), known)

        compose.onNodeWithText("Import").assertIsNotEnabled()
        compose.onNodeWithText("Account").assertDoesNotExist()
        compose.screenshot("import-already-here")
    }

    @Test
    fun manyCalendarsScroll() {
        show((1..14).map { calendarFile("Calendar $it", it) })

        compose.screenshot("import-many")
    }

    @Test
    fun theSheetReadsInTheLightTheme() {
        show(theme = ThemeBase.Light)

        compose.screenshot("import-light")
    }
}
