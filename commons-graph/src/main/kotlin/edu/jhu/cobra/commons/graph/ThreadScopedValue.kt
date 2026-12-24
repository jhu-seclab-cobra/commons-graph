package edu.jhu.cobra.commons.graph

// Design: docs/design-thread-scoped-value.md#threadscopedvaluet--anyoutside-t

/**
 * A value that outer code chooses for the calling thread while a synchronous action runs, so that code inside the
 * action reads it as [current] without receiving it as an argument. A thread that the action starts does not see it.
 *
 * @param T The type of the value.
 * @param outside The value of [current] when no action of the calling thread runs with a value.
 */
public class ThreadScopedValue<T : Any>(
    private val outside: T,
) {
    private val slot = ThreadLocal<T>()

    /** The value of the innermost action of the calling thread that [within] ran with a value, or `outside`. */
    public val current: T get() = slot.get() ?: outside

    /**
     * Runs [action] with [value] as [current] and restores the enclosing value afterwards, also when [action] throws.
     * A null [value] runs [action] directly: [current] stays what the enclosing action set.
     *
     * @return The result of [action].
     */
    public fun <R> within(
        value: T?,
        action: () -> R,
    ): R {
        if (value == null) return action()
        val enclosing = slot.get()
        slot.set(value)
        try {
            return action()
        } finally {
            if (enclosing == null) slot.remove() else slot.set(enclosing)
        }
    }
}
