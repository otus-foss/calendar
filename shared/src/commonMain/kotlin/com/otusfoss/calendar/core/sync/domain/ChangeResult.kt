package com.otusfoss.calendar.core.sync.domain

/** What became of a change that already shows on screen. */
enum class ChangeResult {
    /** The server has it. */
    Saved,

    /** The server is out of reach; the device keeps the change and sends it later. */
    Waiting,

    /** The server refused it, so it was taken back. */
    Refused,
}

/**
 * A change that shows already but has not left the device, so the user can take it back. It goes out
 * with [send], or by itself at the app's next start.
 */
interface HeldChange {
    /** Takes the change back, as if it never happened. */
    suspend fun undo()

    /** Lets it go to the server, such as once the toast that offers Undo is gone. */
    suspend fun send(): ChangeResult
}

/** A change that could not be made: there is nothing to take back, and sending it says so. */
internal object ImpossibleChange : HeldChange {
    override suspend fun undo() = Unit

    override suspend fun send(): ChangeResult = ChangeResult.Refused
}
