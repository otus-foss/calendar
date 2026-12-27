package com.otusfoss.calendar.testing

/** What changed when among the objects of one type, of which [holds] says what is still there. */
class FakeHistory(
    private val holds: (String) -> Boolean,
) {
    /** The data state: how many changes there were. */
    var state = 0
        private set

    /** `/changes` cannot go back before this state, as after the server lost its history. */
    var forgotten = 0

    /** Whether `/changes` leaves out what was made and deleted since, as RFC 8620, section 5.2 allows. */
    var omitsShortLived = false

    private val log = mutableListOf<Entry>()

    fun record(
        id: String,
        created: Boolean,
    ) {
        state++
        log += Entry(state, id, created)
    }

    /** Ids changed since [since], at most [max], and the state they lead to. */
    fun changesSince(
        since: Int,
        max: Int,
    ): FakeChanges {
        val later = log.filter { it.state > since }
        val ids = later.map { it.id }.distinct().take(max)
        val complete = ids.size == later.map { it.id }.distinct().size
        val upTo = if (complete) state else later.takeWhile { it.id in ids }.last().state
        val window = later.filter { it.state <= upTo }.groupBy { it.id }
        val present = window.filterKeys(holds)
        return FakeChanges(
            newState = upTo,
            hasMore = !complete,
            created = present.filterValues { it.first().created }.keys.toList(),
            updated = present.filterValues { !it.first().created }.keys.toList(),
            // As RFC 8620 (section 5.2) asks, one that was made and deleted meanwhile is not named at all.
            destroyed = window.filterValues { !it.first().created }.keys.filterNot(holds),
        )
    }

    private class Entry(
        val state: Int,
        val id: String,
        val created: Boolean,
    )
}

class FakeChanges(
    val newState: Int,
    val hasMore: Boolean,
    val created: List<String>,
    val updated: List<String>,
    val destroyed: List<String>,
)
