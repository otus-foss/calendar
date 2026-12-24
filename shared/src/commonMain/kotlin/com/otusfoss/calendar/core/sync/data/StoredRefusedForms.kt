package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.storage.StoreSpec
import com.otusfoss.calendar.core.storage.TextCodec
import com.otusfoss.calendar.core.sync.domain.RefusedForm
import com.otusfoss.calendar.core.sync.domain.RefusedForms
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.uuid.Uuid

/** The refused forms in [copy], which takes each over from the change that was refused. */
internal class StoredRefusedForms(
    private val copy: DeviceCopy,
) : RefusedForms {
    override val all: Flow<List<RefusedForm>> = copy.state.map { it.refusedForms }.distinctUntilChanged()

    /** Keeps the form [text] of an event of [loginId] that was turned down before a change was made of it. */
    suspend fun keep(
        loginId: String,
        text: List<String>,
    ) {
        if (text.isEmpty()) return
        copy.update { it.copy(refusedForms = it.refusedForms + RefusedForm(Uuid.random().toString(), loginId, text)) }
    }

    override suspend fun drop(id: String) {
        copy.update { state -> state.copy(refusedForms = state.refusedForms.filterNot { it.id == id }) }
    }
}

/**
 * The forms these changes came from. Of several for one event only the last, which has what the ones
 * before it said.
 */
internal fun List<WaitingChange>.forms(): List<RefusedForm> =
    filter { it.form.isNotEmpty() }
        .associateBy { it.ref }
        .values
        .map { RefusedForm(it.id, it.loginId, it.form) }

/** With [changes] as refused, which never came into the queue. */
internal fun CopyState.turningDown(changes: List<WaitingChange>): CopyState =
    copy(refused = refused + changes.map { it.id }, refusedForms = refusedForms + changes.forms())

/** The refused forms, by id, written at once, since the change that held one leaves the queue with it. */
internal object RefusedFormStore : StoreSpec<String, RefusedForm>(
    "refused_forms",
    TextCodec.Text,
    TextCodec.json(RefusedForm.serializer()),
    commit = true,
)
