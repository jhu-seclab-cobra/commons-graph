# Glossary — Graph Algorithms

## Search and Components

### Depth-first search
- **Definition:** A graph traversal that follows each newly reached node's outgoing edges before returning to the node that discovered it.
- **Example:** `a → b → c` → discovery order `a, b, c`.
- **Source:** `algorithm/StronglyConnected.kt` `TarjanSearch`; `algorithm/DominatorTree.kt` `LengauerTarjan`; `algorithm/DepthFirstWalk.kt` `depthFirstSequence`; `algorithm/TerminalAnswers.kt` `collectTerminalAnswers`; `algorithm/NestedWalk.kt` `walkNested`; `algorithm/VersionFold.kt` `foldVersions`; `algorithm/MemoizedRewrite.kt` `memoizedRewrite`; `algorithm/TerminalVertices.kt` `terminalVertices`; `algorithm/ReversePostorder.kt` `reversePostorder`; `algorithm/ExpansionWalks.kt` `expandedLeaves`, `projectionsOfReached`, `isEveryNodeAllowed`
- **Literature:** [@tarjan_depthfirst_1972, sec. 2] — borrowed

### Breadth-first search
- **Definition:** A traversal that visits vertices in order of increasing distance from a start, with distance measured in edges.
- **Example:** `a → b, a → c, b → d` → the search from `a` discovers `b` and `c` before `d`.
- **Source:** `algorithm/Walk.kt` `forEachBreadthFirst`, `breadthFirstSequence`; `algorithm/VisibleEntries.kt` `forEachVisibleEntry`; `algorithm/ReachableGroups.kt` `scanReachableGroups`; `algorithm/StateWalk.kt` `walkStates` (queue); `algorithm/ContainerSlots.kt` `walkSlots`; `algorithm/ClosureIndex.kt` `closureIndex`; `algorithm/FirstMarkedWalk.kt` `firstMarkedWalk`; `algorithm/InsertionPropagation.kt` `propagateInsertion`

### Reachable keys
- **Definition:** The start key and the keys reached through items that pass the caller’s filter, in discovery order.
- **Example:** `a → b → c` with `b` rejected → only `a` is included.
- **Source:** `algorithm/Walk.kt` `reachableKeys`

### Object walk
- **Definition:** A depth-first search that distinguishes objects by reference identity and collects the identifiers of reachable objects.
- **Example:** Two equal objects with different references and identifiers `x` and `y` → both identifiers occur in the result.
- **Source:** `algorithm/ObjectWalk.kt` `collectObjectIds`

### Cycle cut
- **Definition:** A result supplied in place of a recursive search when the requested key is already on the search stack.
- **Example:** `a → b → a` with cut value `0` → the read of `a` from `b` returns `0`.
- **Source:** `algorithm/CycleCutSearch.kt` `CycleCutSearch`

### Nearest targets
- **Definition:** The distances and selected next steps from vertices that can reach at least one target by a shortest path.
- **Example:** `a → b → t` with target `t` → the distance from `a` is `2` and its next vertex is `b`.
- **Source:** `algorithm/NearestTargets.kt` `NearestTargets`, `nearestTargets`

### Tagged stop
- **Definition:** A value recorded at a position with a tag identifying either a direct stop or the reader that delivered it.
- **Example:** A direct stop of `v` at `p` → the tags for `v` at `p` include `null`.
- **Source:** `algorithm/TaggedStops.kt` `TaggedStops`

### Stop trace
- **Definition:** The positions, direct stops and readers found by tracing one stopped value back from selected roots.
- **Example:** Reader `r` carries `v` from a direct stop at `p` to `q` → the trace from `q` includes both positions, `p` as direct and `r` as reader.
- **Source:** `algorithm/StopTrace.kt` `StopTrace`

### Indexed state graph
- **Definition:** A graph whose vertices are the first states reached for distinct keys, numbered in discovery order, with outgoing transitions indexed by those numbers.
- **Example:** Keys reached in order `a, b, a` → the graph has state indices `0` and `1`.
- **Source:** `algorithm/IndexedStateGraph.kt` `IndexedStateGraph`

### Single-parent chain
- **Definition:** A sequence starting at a given state that follows one parent at each step until a root, fork, repeated key or unavailable parent list.
- **Example:** `parents(a) = [b]` and `parents(b) = []` → the chain is `a, b` and ends at a root.
- **Source:** `algorithm/SingleParentChain.kt` `SingleParentChain`

### Backward proof
- **Definition:** A predecessor search that must reach a goal, admit each visited point within budget and obtain predecessors for every visited non-goal.
- **Example:** `a` has predecessor `g`, both pass the checks and `g` is a goal → the proof succeeds.
- **Source:** `algorithm/BackwardProof.kt` `provesBackwardToGoal`

### Three-valued reachability
- **Definition:** A positive-length path query that distinguishes a reached goal, a complete miss and an incomplete miss.
- **Example:** `a → b` with no goal and an incomplete read at `b` → `null`.
- **Source:** `algorithm/ThreeValuedReach.kt` `reachesOrUnknown`

### Strongly connected component (SCC)
- **Definition:** A maximal set of nodes of a directed graph in which each node is reachable from every other node.
- **Example:** `a → b → c → b` → components `{b, c}` and `{a}`.
- **Source:** `algorithm/StronglyConnected.kt` `tarjanScc`; `algorithm/ComponentClassification.kt` `classifyComponents`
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

### Control dependence
- **Definition:** A relation between a decision and a projected node on the reverse dominator tree paths of some but not all targets, stopping before the decision’s parent in that tree.
- **Example:** `d → a → exit` and `d → b → exit` with identity projection → `a` and `b` depend on `d`.
- **Source:** `algorithm/ControlDependence.kt` `controlDependence`
- **Literature:** [@ferrante_program_1987] — borrowed

## Traversal order

### Postorder walk
- **Definition:** A traversal that emits each key when the search finishes visiting its children.
- **Example:** `a → b, a → c` with `b` first → the walk emits `b, c, a`.
- **Source:** `algorithm/PostorderWalk.kt` `postorderSequence`

### Reverse postorder
- **Definition:** An ordering of vertices from the last to finish in a depth-first search to the first to finish.
- **Example:** `a → b, a → c` with `b` visited first → the search finishes in order `b, c, a`, giving `a, c, b`.
- **Source:** `algorithm/ReversePostorder.kt` `reversePostorder`

## Paths and shared prefixes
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

### Slot path continuation
- **Definition:** A slot path remaining after a walk accounts for the steps it still owes.
- **Example:** `a` has successors `b` and `null` with no steps owed → one continuation starts at `b` and one ends.
- **Source:** `algorithm/SlotPathContinuation.kt` `remaining`

### Slot walk
- **Definition:** A traversal that processes each distinct pair of a value key and a slot once in queue order.
- **Example:** Two values with key `k` offered at slot `a` → one read at `(k, a)`.
- **Source:** `algorithm/SlotWalk.kt` `SlotWalk`

### Loopless path
- **Definition:** A path on which no vertex occurs twice.
- **Example:** `a → b → c` with distinct vertices → a loopless path of length `2`.
- **Source:** `algorithm/LooplessPathSearch.kt` `LooplessPathSearch`
- **Literature:** [@yen_finding_1971] — borrowed

### Ranked edge
- **Definition:** A directed edge with a target index, a caller payload and a rank that orders it among edges leaving the same vertex.
- **Example:** Two edges from `a` to `b` with ranks `0` and `1` → the edge ranked `0` comes first in a tie.
- **Source:** `algorithm/RankedEdge.kt` `RankedEdge`

### Ranked path
- **Definition:** A loopless path represented by its ranked edges in order from the search start.
- **Example:** `a → b → c` with ranked edges `e` then `f` → the path from `a` to `c` is `[e, f]`.
- **Source:** `algorithm/RankedEdge.kt` `RankedPath`; `algorithm/LooplessPathSearch.kt` `search`

### Path set
- **Definition:** A collection of loopless paths to one target with a common prefix and a list of edges excluded immediately after that prefix.
- **Example:** Prefix `a → b` with `b → c` excluded → `a → b → d` belongs to the set for target `d`.
- **Source:** `algorithm/PathSet.kt` `PathSet`

### Spur search
- **Definition:** A search for the shortest loopless extension of a prefix that avoids the edges excluded at the next step.
- **Example:** Prefix `a → b` and excluded edge `b → c` → the search can extend the prefix by `b → d` to target `d`.
- **Source:** `algorithm/LooplessPathSearch.kt` `LooplessPathSearch`
- **Literature:** [@yen_finding_1971] — adapted to the partition of [@lawler_procedure_1972]

### Prefix tree
- **Definition:** A tree of key sequences with one vertex for each distinct prefix, including the empty prefix at the root.
- **Example:** `[a, b]` and `[a, c]` → one child `a` of the root with children `b` and `c`.
- **Source:** `algorithm/PrefixTree.kt` `PrefixTree`

### Prefix shape
- **Definition:** An immutable description of a prefix tree below one vertex that maps each child key to the shape below that child.
- **Example:** `[a, b]` and `[a, c]` → the shape at `a` is `{b ↦ {}, c ↦ {}}`.
- **Source:** `algorithm/PrefixShape.kt` `PrefixShape`; `algorithm/PrefixTree.kt` `shape`

## Positions and targets

### Source position
- **Definition:** A path and offset ordered first by path and then by offset.
- **Example:** `(p, 2)` and `(p, 5)` → the position at offset `2` comes first.
- **Source:** `algorithm/SourcePosition.kt` `SourcePosition`, `sortedByPosition`

### Parallel target
- **Definition:** A resolved vertex paired with the union of labels on edges grouped under one target key.
- **Example:** Two edges to `t` carrying `a` and `b` → one target with labels `{a, b}`.
- **Source:** `algorithm/ParallelTarget.kt` `ParallelTarget`, `parallelTargets`

### Shared search
- **Definition:** A search that associates each request with the result computed once for its target, including a null result.
- **Example:** Two requests for `t` → two pairs with the same result from one search.
- **Source:** `algorithm/SharedSearch.kt` `sharedSearch`
