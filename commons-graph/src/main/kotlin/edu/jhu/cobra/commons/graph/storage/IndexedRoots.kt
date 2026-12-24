package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.NodeID
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.intVal
import edu.jhu.cobra.commons.value.strVal

// Design: docs/design-indexed-roots.md#indexedroots

/**
 * Numbers the root nodes of one [IStorage] from 0 and keeps three indexes in its metadata: the ID of the root of each
 * number, the path of each number and the number of each path. Each entry is read and written directly, so a lookup
 * is one metadata read and no index is held in memory. The class holds no node and no property: the caller creates
 * the node, passes its ID, and sets any property of its own.
 *
 * @param storage The storage whose metadata holds the counter and the indexes.
 * @param counterKey The metadata entry of the counter: the count of numbered roots, an [IntVal], read when the object
 *   is made (0 when absent).
 * @param idKeyPrefix The prefix of the entry of a number whose value is the root ID, a [StrVal].
 * @param pathKeyPrefix The prefix of the entry of a number whose value is the path, a [StrVal].
 * @param numberKeyPrefix The prefix of the entry of a path whose value is the number, an [IntVal].
 */
public class IndexedRoots(
    private val storage: IStorage,
    counterKey: String,
    private val idKeyPrefix: String,
    private val pathKeyPrefix: String,
    private val numberKeyPrefix: String,
) {
    private val counter = MetadataCounters(storage, counterKey) { root, _ -> root }

    /**
     * Gives the root [rootId] the next number and writes its ID entry and its path entry. The counter entry holds
     * the count after this call.
     *
     * @param rootId The ID of the root node, which the caller has created.
     * @param path The path of the root.
     * @return The number of the root: 0 for the first root, then one more each call.
     */
    public fun add(
        rootId: NodeID,
        path: String,
    ): Int =
        storage.criticalSection {
            val number = Math.toIntExact(counter.next() - 1)
            storage.setMeta("$idKeyPrefix$number", rootId.strVal)
            storage.setMeta("$pathKeyPrefix$number", path.strVal)
            number
        }

    /** The ID of the root of [number], or null when no root has it. */
    public fun idOf(number: Int): NodeID? = (storage.getMeta("$idKeyPrefix$number") as? StrVal)?.core

    /** The path of the root of [number], or null when no root has it. */
    public fun pathOf(number: Int): String? = (storage.getMeta("$pathKeyPrefix$number") as? StrVal)?.core

    /** The number recorded for [path] by [setNumber], or null when none is recorded. */
    public fun numberOf(path: String): Int? = (storage.getMeta("$numberKeyPrefix$path") as? IntVal)?.core?.toInt()

    /** Records [number] as the number of [path], replacing an earlier record. */
    public fun setNumber(
        path: String,
        number: Int,
    ) {
        storage.setMeta("$numberKeyPrefix$path", number.intVal)
    }
}
