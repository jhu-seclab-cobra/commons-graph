package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-edge-type-property.md#kepttypes

/**
 * Ends the types that node objects keep after a read. A storage and every view over it share one instance.
 *
 * A node object keeps a type together with the value of [ended] at that read, and uses it while the value is the same.
 * A storage calls [end] before it deletes a node or changes a present type, inside the critical section of that change:
 * a reader without the lock then gets the old type until the section starts and waits for the new one afterwards.
 * Removed and restored rows need no call, since a [RevertNotice] names their nodes.
 */
internal class KeptTypes {
    /** How often the kept types ended. */
    @Volatile
    var ended: Int = 0
        private set

    // The properties whose values node objects keep. Each graph adds at most a few, so adding copies the set.
    @Volatile
    private var properties: Set<String> = emptySet()

    /** Ends every type kept so far; the caller holds the critical section of the storage, if the storage has one. */
    fun end() {
        ended++
    }

    /** Watches the changes of [property] from now on; the caller is in the section of the first read it keeps. */
    fun watch(property: String) {
        if (property !in properties) properties = properties + property
    }

    /** Ends the kept types when [changes] gives a watched property a value other than its present one in [stored]. */
    inline fun <V : Any> endBefore(changes: Map<String, V?>, stored: (String) -> V?) {
        for (property in properties) {
            if (property !in changes) continue
            val present = stored(property)
            if (present != null && present != changes[property]) end()
        }
    }
}

/** Whether the calling thread is in no critical section of this storage, so that every change it reads is complete. */
internal fun IStorage.isOutsideCriticalSection(): Boolean {
    val lock = criticalSectionLock ?: return true
    return lock.holdsOfCurrentThread() == 0
}
