package com.otusfoss.calendar.feature.invitations.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.feature.invitations.domain.typedPeople
import kotlinx.datetime.LocalDateTime

private val SEPARATORS = setOf(',', ';', '\n')

/** Where the saved entries are: the moved end, the size of the list, and then the people. */
private const val SAVED_END = 3
private const val SAVED_COUNT = 4
private const val SAVED_BEFORE_PEOPLE = 5

/** What the user changes on the invite page. It survives recreation. */
@Stable
internal class InvitePeopleState(
    people: List<Person>,
    typed: String = "",
    showingTimes: Boolean = false,
    moved: EventTime? = null,
    /** Who was invited as the page opened, which tells what the user changed since. */
    val opened: List<Person> = people,
) {
    /** Everyone in the "To" line. */
    var people by mutableStateOf(people)
        private set
    var typed by mutableStateOf(typed)
        private set
    var showingTimes by mutableStateOf(showingTimes)
        private set

    /** The user's own addresses in the event's account, in lowercase; null until they are read. */
    var own by mutableStateOf<Set<String>?>(null)
        private set

    /** The calendar address of each guest whose email is another one, both in lowercase. */
    var calendarAddresses by mutableStateOf(emptyMap<String, String>())

    /** Who the typed text would add. */
    val typedNewcomers: List<Person> get() = newcomers(typedPeople(typed).people)

    /** The free time the event would move to; null to leave it where it is. */
    var moved by mutableStateOf(moved)

    /** Takes the user's [addresses], which are never added, and takes back one added before this. */
    fun leaveOut(addresses: Set<String>) {
        own = addresses
        people = people.filterNot { it !in opened && it.email.lowercase() in addresses }
    }

    fun type(text: String) {
        typed = text
        if (text.lastOrNull() in SEPARATORS) commit()
    }

    /** Turns what looks like an address into people; the rest stays in the field. */
    fun commit() {
        val read = typedPeople(typed)
        add(read.people)
        typed = read.rest
    }

    /** Adds [person] from the suggestions, in place of what was typed to find them. */
    fun pick(person: Person) {
        add(listOf(person))
        typed = ""
    }

    private fun add(more: List<Person>) {
        people = people + newcomers(more)
    }

    /** Those of [more] the line takes: the ones not in it yet who are not the user. */
    private fun newcomers(more: List<Person>): List<Person> {
        val lined = people.map { it.email.lowercase() }
        val there = own.orEmpty() + lined + lined.mapNotNull { calendarAddresses[it] }
        return more.distinctBy { it.email.lowercase() }.filterNot { it.email.lowercase() in there }
    }

    fun removeLast() {
        people = people.dropLast(1)
    }

    /** Takes the person at [index] back into the field, to correct or delete. */
    fun edit(index: Int) {
        commit()
        val person = people.getOrNull(index) ?: return
        people = people - person
        val address = person.name?.let { "$it <${person.email}>" } ?: person.email
        // What was typed and is no address yet stays in front of it.
        typed = listOf(typed.trim(), address).filter { it.isNotEmpty() }.joinToString()
    }

    fun showTimes() {
        commit()
        showingTimes = true
    }

    /** Goes back to the "To" line and leaves the event where it is. */
    fun closeTimes() {
        showingTimes = false
        moved = null
    }

    companion object {
        val Saver: Saver<InvitePeopleState, Any> =
            listSaver<InvitePeopleState, String>(
                save = { state ->
                    val time = state.moved
                    listOf(state.typed, state.showingTimes.toString()) +
                        listOf(time?.start?.toString().orEmpty(), time?.end?.toString().orEmpty()) +
                        state.people.size.toString() +
                        (state.people + state.opened).flatMap { listOf(it.email, it.name.orEmpty()) }
                },
                restore = ::restored,
            )

        private fun restored(saved: List<String>): InvitePeopleState {
            val (typed, showing, start) = saved
            val end = saved[SAVED_END]
            val count = saved[SAVED_COUNT].toInt()
            val all = saved.drop(SAVED_BEFORE_PEOPLE).chunked(2, ::savedPerson)
            val moved = if (start.isEmpty()) null else EventTime(LocalDateTime.parse(start), LocalDateTime.parse(end))
            return InvitePeopleState(all.take(count), typed, showing.toBoolean(), moved, all.drop(count))
        }

        private fun savedPerson(entry: List<String>): Person = Person(entry[0], entry[1].ifEmpty { null })
    }
}
