package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.theme.motion.MotionCurve
import com.otusfoss.core.designsystem.theme.motion.MotionSpeed
import com.otusfoss.core.designsystem.theme.motion.motionTween
import kotlinx.coroutines.flow.drop
import kotlinx.datetime.LocalDate
import kotlin.math.abs

/**
 * Pages of [step] days, of which one starts at [selected]. A sideways swipe runs [onPage] with the
 * pages it moved; a selection made elsewhere slides or jumps the pager to it.
 */
@Composable
internal fun DayPager(
    selected: LocalDate,
    step: Int,
    onPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable (first: LocalDate) -> Unit,
) {
    key(step) {
        val epochDay = selected.toEpochDays()
        val phase = epochDay.mod(step.toLong())
        val target = (epochDay.floorDiv(step.toLong()) + CENTER).toInt()
        val pager = rememberPagerState(initialPage = target) { CENTER * 2 }
        val latest by rememberUpdatedState(target)
        val move by rememberUpdatedState(onPage)
        val turn = motionTween<Float>(MotionSpeed.Normal, MotionCurve.Enter)

        LaunchedEffect(target) {
            val distance = abs(pager.currentPage - target)
            if (distance == 1) {
                pager.animateScrollToPage(target, animationSpec = turn)
            } else if (distance > 1) {
                pager.scrollToPage(target)
            }
        }
        LaunchedEffect(pager) {
            snapshotFlow { pager.settledPage }.drop(1).collect { if (it != latest) move(it - latest) }
        }
        HorizontalPager(pager, modifier.fillMaxSize()) { index ->
            page(LocalDate.fromEpochDays((index - CENTER).toLong() * step + phase))
        }
    }
}

/** The page of the epoch's first day, far enough from both ends that no one reaches them. */
private const val CENTER = 100_000
