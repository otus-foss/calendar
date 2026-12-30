package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlin.math.abs
import kotlin.math.sign

/**
 * The first day each page of a [DayPager] shows. Pages are numbered from an anchor, which moves only
 * while the pager rests, so no page on screen changes its days under the user. A day that no page
 * starts with, such as the day after a three day page's first, is pinned to the neighbor on its side
 * until the pager rests there.
 */
@Stable
internal class DayPages(
    private val pager: PagerState,
    private val step: Int,
    selected: LocalDate,
) {
    // The pager may come back on any page, which then shows the selected day from its first frame.
    private var anchor by mutableStateOf(anchorFor(selected, pager.currentPage))
    private val pinned = mutableStateMapOf<Int, LocalDate>()

    fun firstOf(page: Int): LocalDate = pinned[page] ?: anchor.plus((page - CENTER) * step, DateTimeUnit.DAY)

    /** Slides to [day] when it is at most a page away, else shows it at once. */
    suspend fun show(
        day: LocalDate,
        turn: AnimationSpec<Float>,
    ) {
        val current = pager.currentPage
        val shown = firstOf(current)
        val away = shown.daysUntil(day)
        if (abs(away) > step) {
            pinned.clear()
            anchor = anchorFor(day, current)
            pager.scrollToPage(current)
        } else if (away != 0) {
            pinned[current] = shown
            pinned[current + away.sign] = day
            pager.animateScrollToPage(current + away.sign, animationSpec = turn)
        } else if (pager.currentPageOffsetFraction != 0f) {
            pager.animateScrollToPage(current, animationSpec = turn)
        }
    }

    /** Numbers the pages from the one at rest, which changes no day on screen, and gives its first day. */
    fun rest(): LocalDate {
        val page = pager.settledPage
        val first = firstOf(page)
        anchor = anchorFor(first, page)
        pinned.clear()
        return first
    }

    /** The first day of the [CENTER] page when [page] starts on [day]. */
    private fun anchorFor(
        day: LocalDate,
        page: Int,
    ): LocalDate = day.plus((CENTER - page) * step, DateTimeUnit.DAY)

    companion object {
        /** The page the pager starts on, far enough from both ends that no one reaches them. */
        const val CENTER = 100_000
    }
}
