package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-algorithm-loopless-paths.md#looplesspathsearchpout-sources-start-onspursearch--

// Shortest first; among equal lengths the path whose first differing edge has the lower rank first.
private val SHORTEST_FIRST =
    Comparator<PathSet<*>> { left, right ->
        val byLength = left.shortest.size.compareTo(right.shortest.size)
        if (byLength != 0) {
            byLength
        } else {
            left.shortest.zip(right.shortest).firstNotNullOfOrNull { (l, r) ->
                l.rank.compareTo(r.rank).takeIf { it != 0 }
            } ?: 0
        }
    }

/**
 * The shortest loopless paths from a start node to a target of an indexed graph, found by Yen's k shortest loopless
 * paths with Lawler's partition.
 *
 * Nodes are the indices `0 until out.size`; [out] and [sources] have that one size. A path leaves [start] once and
 * visits no node twice, so [start] is on every prefix. Path length is the edge count. Among paths of equal length the
 * one whose first differing edge has the lower [RankedEdge.rank] comes first.
 *
 * A spur search is one backward breadth-first search from the target outside the prefix, then the first edge in tie
 * order whose target is nearest, and at each node the first edge in tie order that is one edge nearer. Each spur
 * search costs O(V + E + KΔ) for V nodes, E edges, K = `extraPaths + 1` kept paths and Δ the maximum out-degree; the
 * test of an edge against the excluded ones scans up to K edges.
 *
 * @param P The payload type of the edges; the search never reads a payload.
 * @param out The edges leaving each node, each node's edges in rank order. The caller changes none during a search.
 * @param sources The nodes with an edge into each node, one entry per such edge, so a node with two parallel edges
 *   into another appears twice. The caller changes none during a search.
 * @param start The index of the node every path starts at.
 * @param onSpurSearch Called once per spur search, before the search; an observation seam for tests and counters.
 */
public class LooplessPathSearch<P>(
    private val out: List<List<RankedEdge<P>>>,
    private val sources: List<List<Int>>,
    private val start: Int,
    private val onSpurSearch: () -> Unit = {},
) {
    /**
     * The shortest path from the start to [target] if one exists, up to [extraPaths] more, and the sets of the
     * loopless paths that remain.
     *
     * Takes one spur search for the initial path and one for each set a kept path leaves; at most
     * `1 + (extraPaths + 1) * L` spur searches for L edges on the longest kept path.
     *
     * @param target The index of the node the paths end at.
     * @param extraPaths The number of paths kept beside the shortest, at least 0.
     * @return The kept paths, and the dropped sets; a target no path reaches gives neither.
     */
    public fun search(
        target: Int,
        extraPaths: Int,
    ): PathSearchResult<P> {
        val kept = mutableListOf<RankedPath<P>>()
        val open = mutableListOf<PathSet<P>>()
        spur(target, emptyList(), emptyList())?.let(open::add)
        while (kept.size <= extraPaths) {
            val next = open.minWithOrNull(SHORTEST_FIRST) ?: break
            open.remove(next)
            kept += next.shortest
            open += partition(target, next)
        }
        return PathSearchResult(kept, open)
    }

    // The sets that remain of [taken] once its shortest path is kept: the set without that path's first edge
    // after the prefix, and the sets that follow the path one edge further each time.
    private fun partition(
        target: Int,
        taken: PathSet<P>,
    ): List<PathSet<P>> {
        val path = taken.shortest
        val branching = listOf(taken.prefix to taken.excluded + path[taken.prefix.size])
        val following = (taken.prefix.size + 1 until path.size).map { path.subList(0, it) to listOf(path[it]) }
        return (branching + following).mapNotNull { (prefix, excluded) -> spur(target, prefix, excluded) }
    }

    private fun spur(
        target: Int,
        prefix: RankedPath<P>,
        excluded: List<RankedEdge<P>>,
    ): PathSet<P>? {
        onSpurSearch()
        val onPrefix = prefix.mapTo(hashSetOf(start)) { it.target }
        val distance = distancesTo(target, onPrefix)
        val from = prefix.lastOrNull()?.target ?: start
        val candidates = out[from].filter { it !in excluded && distance[it.target] >= 0 }
        val first = candidates.minWithOrNull(compareBy({ distance[it.target] }, { it.rank })) ?: return null
        val tail =
            generateSequence(first) { edge ->
                if (edge.target == target) return@generateSequence null
                out[edge.target].firstOrNull { distance[it.target] == distance[edge.target] - 1 }
            }.toList()
        return PathSet(prefix, excluded, prefix + tail)
    }

    // The edge count of the shortest path from each node to [target] outside [forbidden]; -1 where none exists.
    private fun distancesTo(
        target: Int,
        forbidden: Set<Int>,
    ): IntArray {
        val distance = IntArray(out.size) { -1 }
        distance[target] = 0
        val queue = ArrayDeque(listOf(target))
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            for (source in sources[node]) {
                if (source in forbidden || distance[source] >= 0) continue
                distance[source] = distance[node] + 1
                queue += source
            }
        }
        return distance
    }
}
