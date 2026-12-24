package edu.jhu.cobra.commons.graph.partition

import edu.jhu.cobra.commons.graph.NodeID
import java.util.concurrent.ConcurrentHashMap

// Design: docs/design-partition-membership.md#partitionmembershipk--anyglobalkey-k-initialkeys-setk

/**
 * The partitions one request reaches and the elements it looked up itself.
 *
 * A request reaches either a restricted set of partitions or every partition. A restricted set becomes every
 * partition when [reach] meets a partition outside it. An element is held by the request when every partition is
 * reached, the request looked the element up, or one of the partitions the element belongs to is reached or is the
 * global partition. Reads and updates are thread-safe.
 *
 * @param K The type of a partition key.
 * @param globalKey The key of the partition that every request holds and that belongs to no other partition.
 * @param initialKeys The partitions the request reaches, or null for every partition.
 */
public open class PartitionMembership<K : Any>(private val globalKey: K, initialKeys: Set<K>?) {

    // Null is every partition. The set is replaced as a whole and never changed in place.
    @Volatile
    private var reached: Set<K>? = initialKeys

    private val lookedUp: MutableSet<NodeID> = ConcurrentHashMap.newKeySet()

    /** Makes every partition reached when the code of the partition [key] runs and is outside the reached ones. */
    public fun reach(key: K) {
        val keys = reached ?: return
        if (key !in keys) reached = null
    }

    /** Notes that the request looked up the element [element]. */
    public fun lookUp(element: NodeID) {
        lookedUp += element
    }

    /**
     * Whether the request holds the element [element] that belongs to the partitions [keys]: every partition is
     * reached, the request looked the element up, or a key of [keys] is reached or is the global key.
     */
    public fun holds(element: NodeID, keys: Set<K>): Boolean {
        val reached = reached ?: return true
        return element in lookedUp || keys.any { it in reached || it == globalKey }
    }
}
