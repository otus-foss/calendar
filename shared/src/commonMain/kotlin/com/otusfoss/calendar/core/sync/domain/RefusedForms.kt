package com.otusfoss.calendar.core.sync.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** The form of an event that could not be saved, as the [text] its page can open again. */
@Serializable
data class RefusedForm(
    val id: String,
    val loginId: String,
    val text: List<String>,
)

/** The forms of refused events, kept through restarts until the user has dealt with each. */
interface RefusedForms {
    val all: Flow<List<RefusedForm>>

    /** The user opened the form again, or put it away. */
    suspend fun drop(id: String)
}
