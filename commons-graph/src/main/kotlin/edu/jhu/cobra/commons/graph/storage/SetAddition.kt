package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-set-addition.md#istorageaddmembermember-v-read----setv-write-setv---unit-boolean

/**
 * Adds [member] to a stored set and returns whether [write] ran successfully. A hit on the first [read] skips
 * the critical section. A miss rechecks inside [criticalSection] before writing the union.
 *
 * [read] supplies a stable snapshot or null for an absent set. [write] replaces that set or fails without changing
 * it. Callback failures propagate. Concurrent writers must share the same thread-safe storage and critical section.
 */
public fun <V> IStorage.addMember(
    member: V,
    read: () -> Set<V>?,
    write: (Set<V>) -> Unit,
): Boolean {
    if (read()?.contains(member) == true) return false
    return criticalSection {
        val current = read().orEmpty()
        if (member in current) return@criticalSection false
        write(current + member)
        true
    }
}
