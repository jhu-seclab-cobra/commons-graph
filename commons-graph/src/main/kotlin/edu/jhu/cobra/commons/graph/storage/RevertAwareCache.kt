package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-storage-revert-cache.md#revertawarecache

/**
 * A keyed read cache that serves hits only after [complete] and drops everything when a new run begins or its
 * storage reverts. The caller supplies the loader; the cache holds no domain type.
 *
 * Reads before [complete] bypass the cache: each calls [load] and keeps nothing. After [complete], the first read
 * of a key calls [load] and keeps the result, and a later read of that key returns it without calling [load].
 * [restart] and every revert of the storage clear the kept results and the completion mark, so reads bypass the
 * cache again until the next [complete]. A cache over a storage that is not an [IRevertibleStorage] keeps nothing,
 * since it cannot learn that its kept results went stale.
 *
 * Not thread-safe: calls to [get], [restart] and [complete] come from one thread at a time. The revert listener
 * runs inside the storage's critical section, so a revert and a read of the same cache must not race.
 *
 * @param K The key of a read.
 * @param V The loaded result of a read.
 * @param storage The storage whose reverts invalidate the kept results. The cache subscribes with
 *   [IRevertibleStorage.addRevertListener] when this is an [IRevertibleStorage], and the storage holds the
 *   subscription for its own lifetime.
 * @param load Reads the result of one key; called once per miss and once per bypassing read, and never on a hit.
 */
public class RevertAwareCache<K, V>(
    storage: Any?,
    private val load: (K) -> V,
) {
    private var completed = false
    private val kept = HashMap<K, V>()
    private val revertible = (storage as? IRevertibleStorage)?.also { it.addRevertListener { restart() } } != null

    /** The result of [key]: the kept one on a hit, otherwise [load] of [key], kept only after [complete]. */
    public operator fun get(key: K): V =
        if (completed) kept.getOrPut(key) { load(key) } else load(key)

    /** Drops the kept results and the completion mark: the state the kept results describe is about to change. */
    public fun restart() {
        completed = false
        kept.clear()
    }

    /** Marks the current run complete, so later reads keep their results; the mark stays clear without a revertible storage. */
    public fun complete() {
        completed = revertible
    }
}
