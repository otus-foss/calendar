package com.otusfoss.calendar.app.pages

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanelScope
import com.otusfoss.core.designsystem.shared.panels.components.PageSearch

/**
 * What search adds to the Schedule: the field in its header, the pills under it, and the results
 * over its content. The Schedule passes each part to the matching slot of its screen.
 */
internal class SearchSlots(
    val field: PageSearch,
    val pills: @Composable ContextPanelScope.() -> Unit,
    val results: @Composable ColumnScope.() -> Unit,
)

/**
 * Hands [page] the parts of search, or null while there is no search, and the page shows no search
 * button then. Package F3 builds search.
 */
@Composable
internal fun PageContext.WithSearch(page: @Composable (SearchSlots?) -> Unit) {
    page(null)
}
