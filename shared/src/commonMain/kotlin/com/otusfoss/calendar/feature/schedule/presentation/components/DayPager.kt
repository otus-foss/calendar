package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.theme.motion.MotionCurve
import com.otusfoss.core.designsystem.theme.motion.MotionSpeed
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.scheduling.CpuScheduler
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.datetime.LocalDate

/**
 * Pages of [step] days, of which one starts at [selected]. Each time the pager comes to rest on a page
 * that starts on another day, such as after a swipe, or a touch that stops a slide, [onTurn] gets that
 * day. A selection made elsewhere slides the pager to it when it is at most a page away.
 */
@Composable
internal fun DayPager(
    selected: LocalDate,
    step: Int,
    onTurn: (first: LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable (first: LocalDate) -> Unit,
) {
    key(step) {
        val pager = rememberPagerState(initialPage = DayPages.CENTER) { DayPages.CENTER * 2 }
        val pages = remember(pager) { DayPages(pager, step, selected) }
        val latest by rememberUpdatedState(selected)
        val turned by rememberUpdatedState(onTurn)
        val turn = motionTween<Float>(MotionSpeed.Normal, MotionCurve.Enter)

        LaunchedEffect(pages, selected) { pages.show(selected, turn) }
        LaunchedEffect(pages) {
            snapshotFlow { pager.settledPage to pager.isScrollInProgress }
                .drop(1)
                .collectLatest { (_, scrolling) ->
                    if (scrolling) return@collectLatest
                    // A slide that takes over from another one starts within the same frame.
                    withFrameNanos {}
                    if (pager.isScrollInProgress) return@collectLatest
                    val first = pages.rest()
                    if (first != latest) turned(first)
                }
        }
        // Work in the background leaves the processor to the frames of a swipe.
        LaunchedEffect(pager) { CpuScheduler.shared.easedWhile(snapshotFlow { pager.isScrollInProgress }) }
        HorizontalPager(pager, modifier.fillMaxSize()) { index ->
            val first = pages.firstOf(index)
            // A page that shows another day starts anew, such as a list at its top.
            key(first) { page(first) }
        }
    }
}
