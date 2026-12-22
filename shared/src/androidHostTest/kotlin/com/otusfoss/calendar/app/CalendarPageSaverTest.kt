package com.otusfoss.calendar.app

import androidx.compose.runtime.saveable.SaverScope
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals

class CalendarPageSaverTest {
    @Test
    fun everyPageComesBackAsItWasSaved() {
        samplePages.forEach { page -> assertEquals(page, CalendarPageSaver.restore(saved(page)), "$page") }
    }

    @Test
    fun aNameItDoesNotKnowRestoresAsTheSchedule() {
        assertEquals(CalendarPage.Schedule, CalendarPageSaver.restore(listOf("Elsewhere")))
    }

    /** A page left out of [CalendarPage.fixed] saves fine but restores as the Schedule. */
    @Test
    fun theFixedListHoldsEveryPageWithoutArguments() {
        val objects = kinds(CalendarPage.Fixed::class).mapNotNull { it.objectInstance }.toSet()
        assertEquals(objects, CalendarPage.fixed.toSet())
    }

    @Test
    fun everyKindOfPageHasASample() {
        val missing = kinds(CalendarPage::class).filter { kind -> samplePages.none { it::class == kind } }
        assertEquals(emptyList(), missing.map { it.simpleName })
    }

    private fun saved(page: CalendarPage): List<String> =
        with(CalendarPageSaver) { SaverScope { true }.save(page) }.orEmpty()

    /** The classes that can be a [CalendarPage], through every sealed interface between. */
    private fun kinds(root: KClass<out CalendarPage>): Set<KClass<out CalendarPage>> =
        root.sealedSubclasses
            .flatMap { if (it.isSealed) kinds(it) else setOf(it) }
            .toSet()
}
