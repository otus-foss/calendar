package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanelScope
import com.otusfoss.core.designsystem.shared.panels.components.PanelExpansion

/**
 * What search adds to the Schedule. The Schedule keeps its page and its panel, and lends search
 * these places. `app` implements this over the search feature; without one the page has no search.
 *
 * While [open], the panel's chevron runs [close], the panel grows by [expansion] in place of the date
 * room, and system back runs [close]. Steps back inside search, such as from shown results to the
 * room, are a back handler in one of the composables here, which then wins over the Schedule's.
 */
interface ScheduleSearch {
    val open: Boolean

    /** Opens search. The Schedule calls this once the date room is shut. */
    fun open()

    fun close()

    /** The room the panel grows for search. It stays in use until it is shut, also after [close]. */
    val expansion: PanelExpansion

    /**
     * The panel's header row after the chevron. While search is shut it holds [pill] with the search
     * button at its end, and a tap on that button runs [onOpen]. While open it holds the field, grown
     * out of that button. [pill] fills the width it gets.
     */
    @Composable
    fun Header(
        pill: @Composable () -> Unit,
        onOpen: () -> Unit,
    )

    /** What shows in the grown room: the ways to narrow the search, and results as the user types. */
    @Composable
    fun Room()

    /** The pills across the panel's edge, such as over shown results; null for none. */
    val pills: (@Composable ContextPanelScope.() -> Unit)?

    /**
     * The bottom bar while [open]: [schedule] to keep the views and New event, another bar, such as
     * "Show 4 events", or null for none.
     */
    fun bar(schedule: @Composable () -> Unit): (@Composable () -> Unit)?

    /**
     * The results in place of the page, or null to leave the page. A list in it takes the padding as
     * content padding, so its last row clears the bar.
     */
    val results: (@Composable (PaddingValues) -> Unit)?
}
