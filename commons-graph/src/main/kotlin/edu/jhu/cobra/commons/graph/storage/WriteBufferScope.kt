package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-buffer-scope.md#interpretationstoragewithbuffercompleted-body

/**
 * Runs [body] in a write buffer opened with [InterpretationStorage.openBuffer], commits the buffer when [completed]
 * returns true for the result, discards it otherwise, and returns that result.
 *
 * When [body], [completed], [WriteBuffer.commit], or [WriteBuffer.discard] throws before the buffer is closed, the
 * buffer is discarded once if still [WriteBuffer.State.OPEN] and the exception propagates unchanged. The buffer is
 * closed once.
 *
 * @param completed Decides from the result of [body] whether to commit the buffer instead of discarding it.
 * @param body The scoped computation whose writes land in the opened buffer.
 */
public inline fun <R> InterpretationStorage.withBuffer(
    completed: (R) -> Boolean,
    body: () -> R,
): R {
    val buffer = openBuffer()
    var committed = false
    try {
        val result = body()
        if (completed(result)) {
            buffer.commit()
            committed = true
        }
        return result
    } finally {
        if (!committed && buffer.state == WriteBuffer.State.OPEN) buffer.discard()
    }
}
