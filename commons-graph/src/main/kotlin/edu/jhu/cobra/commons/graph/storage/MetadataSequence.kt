package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.PropertyMergeLaw
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.intVal

// Design: docs/design-metadata-sequence.md#metadatasequencestorage-istorage-key-string-format-long---string

/**
 * Issues ID texts from 0 with the next count kept in one metadata entry of an [IStorage], beside the counts of
 * [MetadataCounters]. The k-th text is `format(k)` for k from the stored count; the entry always holds the count after
 * the last issued one, as an [IntVal], so a reopened storage continues the sequence.
 *
 * The stored count is read once, when the object is made. Later texts come from the count in memory, never from the
 * entry, which a discarded buffer, a dropped layer or a held buffer can leave lower. Every operation runs inside
 * [criticalSection]; the cost of each text is one [format] call, one increment and one metadata write.
 *
 * @param storage The storage whose metadata holds the count.
 * @param key The metadata entry of the count (0 when absent or not an [IntVal]).
 * @param format The text of an issued count.
 */
public class MetadataSequence(
    private val storage: IStorage,
    private val key: String,
    private val format: (Long) -> String,
) {
    private var count: Long = (storage.getMeta(key) as? IntVal)?.core ?: 0L

    /**
     * The text of the current count; then the count grows by one and the new count is written to the entry as an
     * [IntVal].
     *
     * @throws ArithmeticException when the count overflows.
     */
    public fun next(): String =
        storage.criticalSection {
            val text = format(count)
            count = Math.incrementExact(count)
            storage.setMeta(key, count.intVal)
            text
        }

    /**
     * Records the count now. Closing the result sets the count in memory back to the recorded value and then closes
     * [other]; the caller discards the storage writes of the same period itself, since the close restores the count
     * held in memory only.
     *
     * @param other What the close also closes, such as the result of [MetadataCounters.saveCounts], so one close
     *   restores every counter of the storage.
     */
    public fun saveCount(other: AutoCloseable? = null): AutoCloseable {
        val before = storage.criticalSection { count }
        return AutoCloseable {
            storage.criticalSection { count = before }
            other?.close()
        }
    }

    public companion object {
        /** The law of the entry of a sequence: the stored count or the largest count a writer wrote. */
        public val LARGEST_COUNT: PropertyMergeLaw = MetadataCounters.LARGEST_COUNT
    }
}
