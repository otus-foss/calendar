package com.otusfoss.calendar.core.cache

class InMemoryCalendarCacheTest : CalendarCacheContractTest() {
    override fun newCache(): CalendarCache = InMemoryCalendarCache()
}
