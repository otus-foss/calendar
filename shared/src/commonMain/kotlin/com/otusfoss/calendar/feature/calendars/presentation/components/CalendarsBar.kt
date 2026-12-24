package com.otusfoss.calendar.feature.calendars.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction

/** The bar with the first of [actions] as its main button and the others as words beside it. */
@Composable
internal fun CalendarsBar(actions: List<UiAction>) =
    ActionBar(
        BarAction(actions.first()),
        secondary = actions.drop(1).map { BarAction(UiAction(it.label, onClick = it.onClick)) },
    )
