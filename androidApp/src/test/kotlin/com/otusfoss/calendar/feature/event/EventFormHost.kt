package com.otusfoss.calendar.feature.event

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.Density
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.feature.event.presentation.EventFormExits
import com.otusfoss.calendar.feature.event.presentation.EventFormSources
import com.otusfoss.calendar.feature.event.presentation.EventFormState
import com.otusfoss.calendar.feature.event.presentation.screens.EventFormScreen
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.FakeSettingsRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.core.designsystem.shared.pages.components.BottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.LocalBottomClearance
import com.otusfoss.core.designsystem.shared.pages.elements.PageSurface
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.LocalDateTime

/** The form over fakes, shown as the app shows it: new from 17:00, or of the event at [key]. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EventFormHost(
    private val key: OccurrenceKey? = null,
    val events: FakeEventRepository = FakeEventRepository(),
    private val start: LocalDateTime = LocalDateTime(2026, 10, 14, 17, 0),
) {
    var left = 0
    val saves = mutableListOf<Pair<EventDraft, SeriesScope>>()
    lateinit var state: EventFormState

    @Composable
    fun Page() {
        state =
            remember {
                EventFormState(
                    key,
                    start,
                    EventFormSources(
                        events,
                        FakeCalendarRepository(),
                        FakeSettingsRepository(),
                        SampleCalendars.clock,
                    ),
                    TestScope(UnconfinedTestDispatcher()),
                    EventFormExits({ left++ }, { draft, scope, _ -> saves += draft to scope }),
                )
            }
        CompositionLocalProvider(LocalBottomClearance provides remember { BottomClearance() }) {
            PageSurface { EventFormScreen(state) }
        }
    }
}

internal fun AndroidComposeTestRule<*, MainActivity>.showForm(
    host: EventFormHost,
    theme: ThemeBase = ThemeBase.Otus,
    fontScale: Float = 1f,
): EventFormHost {
    showInTheme(theme) {
        val density = Density(LocalDensity.current.density, fontScale)
        CompositionLocalProvider(LocalDensity provides density) { host.Page() }
    }
    return host
}
