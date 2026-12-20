# Glossary — Graph Algorithms

## Search and Components

### Depth-first search
- **Definition:** A graph traversal that follows each newly reached node's outgoing edges before returning to the node that discovered it.
- **Example:** `a → b → c` → discovery order `a, b, c`.
- **Source:** `algorithm/StronglyConnected.kt` `TarjanSearch`; `algorithm/DominatorTree.kt` `LengauerTarjan`; `algorithm/DepthFirstWalk.kt` `depthFirstSequence`; `algorithm/TerminalAnswers.kt` `collectTerminalAnswers`
- **Literature:** [@tarjan_depthfirst_1972, sec. 2] — borrowed

### Strongly connected component (SCC)
- **Definition:** A maximal set of nodes of a directed graph in which each node is reachable from every other node.
- **Example:** `a → b → c → b` → components `{b, c}` and `{a}`.
- **Source:** `algorithm/StronglyConnected.kt` `tarjanScc`
- **Literature:** [@tarjan_depthfirst_1972, sec. 4] — borrowed

### Reverse topological order
- **Definition:** An order of strongly connected components in which each component precedes every distinct component that reaches it.
- **Example:** `a → b → c` → component order `{c}, {b}, {a}`.
- **Source:** `algorithm/StronglyConnected.kt` `tarjanScc`
- **Literature:** [@tarjan_depthfirst_1972, sec. 4] — same

## Dominators

### Dominator
- **Definition:** A node that lies on every path from a graph's root to a reachable node.
- **Example:** `r → a → b` → `a` is a dominator of `b`.
- **Source:** `docs/design-algorithm.md` Function Specifications; `algorithm/DominatorTree.kt` `immediateDominators`
- **Literature:** [@lengauer_fast_1979, sec. 1] — borrowed

### Immediate dominator
- **Is a:** Dominator
- **Definition:** The dominator of a node other than the node itself that is dominated by every other dominator distinct from that node.
- **Example:** `r → a → b` → the immediate dominator of `b` is `a`.
- **Source:** `algorithm/DominatorTree.kt` `immediateDominators`
- **Literature:** [@lengauer_fast_1979, sec. 1] — borrowed

### Dominator tree
- **Definition:** The rooted tree whose nodes are the reachable nodes of a directed graph and whose parent of each non-root node is its immediate dominator.
- **Example:** `r → a → b` → tree parents `a ↦ r, b ↦ a`.
- **Source:** `algorithm/DominatorTree.kt` `immediateDominators`
- **Literature:** [@lengauer_fast_1979, sec. 1] — borrowed

### Semidominator
- **Definition:** The earliest node in depth-first discovery order that reaches a given node by a nonempty path whose interior nodes are all discovered later than the given node.
- **Example:** `r → a → b` → the semidominator of `b` is `a`.
- **Source:** `algorithm/DominatorTree.kt` `LengauerTarjan`
- **Literature:** [@lengauer_fast_1979, sec. 2] — borrowed

## Traversal order

### Reverse postorder
- **Definition:** An ordering of vertices from the last to finish in a depth-first search to the first to finish.
- **Example:** `a → b, a → c` with `b` visited first → the search finishes in order `b, c, a`, giving `a, c, b`.
- **Source:** `algorithm/ReversePostorder.kt` `reversePostorder`

## Paths

### Trail
- **Definition:** A walk that can repeat a vertex but uses each edge at most once.
- **Example:** `a → b → a → c` → a trail that visits `a` twice using three distinct edges.
- **Source:** `algorithm/TrailSearch.kt` `forEachTrail`

### Root path
- **Definition:** A result of a predecessor walk that pairs a root with the steps leading from that root toward the start of the walk.
- **Example:** `r → a → b` with a search from `b` and no initial steps at `r` → root `r` with steps `[r → a, a → b]`.
- **Source:** `algorithm/RootPath.kt` `RootPath`, `rootPaths`

### Slot path
- **Definition:** A finite description of a walk through caller-defined slots that gives the starting slot, the possible successors of each slot and where the walk can end.
- **Example:** `first = a, next = {a ↦ {b}, b ↦ {a, null}}` → a walk starts at `a` and can stop at `b` or return to `a`.
- **Source:** `algorithm/SlotPath.kt` `SlotPath`, `prependSlots`, `concatenateSlots`; `algorithm/SlotPathContinuation.kt` `remaining`

### Ranked edge
- **Definition:** A directed edge with a target index, a caller payload and a rank that orders it among edges leaving the same vertex.
- **Example:** Two edges from `a` to `b` with ranks `0` and `1` → the edge ranked `0` comes first in a tie.
- **Source:** `algorithm/RankedEdge.kt` `RankedEdge`

### Ranked path
- **Definition:** A loopless path represented by its ranked edges in order from the search start.
- **Example:** `a → b → c` with ranked edges `e` then `f` → the path from `a` to `c` is `[e, f]`.
- **Source:** `algorithm/RankedEdge.kt` `RankedPath`; `algorithm/LooplessPathSearch.kt` `search`

## Shared prefixes

### Prefix tree
- **Definition:** A tree of key sequences with one vertex for each distinct prefix, including the empty prefix at the root.
- **Example:** `[a, b]` and `[a, c]` → one child `a` of the root with children `b` and `c`.
- **Source:** `algorithm/PrefixTree.kt` `PrefixTree`

### Prefix shape
- **Definition:** An immutable description of a prefix tree below one vertex that maps each child key to the shape below that child.
- **Example:** `[a, b]` and `[a, c]` → the shape at `a` is `{b ↦ {}, c ↦ {}}`.
- **Source:** `algorithm/PrefixShape.kt` `PrefixShape`; `algorithm/PrefixTree.kt` `shape`
