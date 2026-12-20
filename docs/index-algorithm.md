# commons-graph — graph algorithm pages

| File | Content |
|---|---|
| [design-algorithm-acquisition-and-checks.md](design-algorithm-acquisition-and-checks.md) | Checking a child count, acquiring a value and finding an ancestor |
| [design-algorithm-adjacency-by-sites.md](design-algorithm-adjacency-by-sites.md) | Vertex, site and target types for `adjacencyBySites` |
| [design-algorithm-ambiguous-groups.md](design-algorithm-ambiguous-groups.md) | `ambiguousGroupMembers`: the types of the ambiguous group selection |
| [design-algorithm-backward-proof.md](design-algorithm-backward-proof.md) | `provesBackwardToGoal`: the types of the backward proof |
| [design-algorithm-backward-targets.md](design-algorithm-backward-targets.md) | `backwardTargets`: the types of the backward target test |
| [design-algorithm-canonical-vertices.md](design-algorithm-canonical-vertices.md) | One vertex kept per identity, in a stable key order |
| [design-algorithm-closure-index.md](design-algorithm-closure-index.md) | Grouping incoming records under their predecessor |
| [design-algorithm-component-classification.md](design-algorithm-component-classification.md) | Component classification over an unclassified predecessor closure |
| [design-algorithm-component-order.md](design-algorithm-component-order.md) | Component placement, dependent closure and node ranking |
| [design-algorithm-container-slots.md](design-algorithm-container-slots.md) | Binding nested slots in breadth-first order |
| [design-algorithm-control-dependence.md](design-algorithm-control-dependence.md) | Control dependence pairs of a flow graph with one exit |
| [design-algorithm-cycle-cut-search.md](design-algorithm-cycle-cut-search.md) | `CycleCutSearch`: the types of the cycle-cut search |
| [design-algorithm-depth-first-walk.md](design-algorithm-depth-first-walk.md) | `depthFirstSequence`: the types of the depth-first walk |
| [design-algorithm-distinct-links.md](design-algorithm-distinct-links.md) | Linking the first source of each eligible key |
| [design-algorithm-edge-targets.md](design-algorithm-edge-targets.md) | Targets by endpoint key and owners by target |
| [design-algorithm-expansion-walks.md](design-algorithm-expansion-walks.md) | Distinct leaves, reached projections and tree validation |
| [design-algorithm-first-marked-walk.md](design-algorithm-first-marked-walk.md) | Walking incoming markers and keeping the first per key |
| [design-algorithm-incomplete-components.md](design-algorithm-incomplete-components.md) | `incompleteComponents` inputs and result |
| [design-algorithm-insertion-propagation.md](design-algorithm-insertion-propagation.md) | Passing each new insertion on to its readers |
| [design-algorithm-keyed-lookup.md](design-algorithm-keyed-lookup.md) | A per-key lookup served by a direct read or by one scan indexed by key |
| [design-algorithm-level-reads.md](design-algorithm-level-reads.md) | `readLevels`: the types of the level reads |
| [design-algorithm-loopless-paths.md](design-algorithm-loopless-paths.md) | Loopless path search over indexed adjacency |
| [design-algorithm-matching-ancestor.md](design-algorithm-matching-ancestor.md) | Matching adjacent items on a parent chain |
| [design-algorithm-memoized-rewrite.md](design-algorithm-memoized-rewrite.md) | Reusing the rewrite of a completed vertex |
| [design-algorithm-nearest-targets.md](design-algorithm-nearest-targets.md) | Distances and next steps from every node to its nearest target |
| [design-algorithm-neighbor-grouping.md](design-algorithm-neighbor-grouping.md) | Distinct neighbors of each source and distinct neighbor pairs |
| [design-algorithm-nested-walk.md](design-algorithm-nested-walk.md) | `walkNested` item and exit events |
| [design-algorithm-object-walk.md](design-algorithm-object-walk.md) | Identity walk that collects identifiers |
| [design-algorithm-pair-visits.md](design-algorithm-pair-visits.md) | Visits of each eligible item with the later eligible items and every other item |
| [design-algorithm-parallel-targets.md](design-algorithm-parallel-targets.md) | Parallel target grouping, position order and shared target search |
| [design-algorithm-postorder-walk.md](design-algorithm-postorder-walk.md) | `postorderSequence`: the types of the postorder walk |
| [design-algorithm-prefix-tree.md](design-algorithm-prefix-tree.md) | `PrefixShape`, `PrefixTree`: the types of the shared-prefix tree |
| [design-algorithm-reachability.md](design-algorithm-reachability.md) | A cached reachability search that answers recursive requests |
| [design-algorithm-reachable-groups.md](design-algorithm-reachable-groups.md) | Scanning groups until one fails or one is reached |
| [design-algorithm-reader-paths.md](design-algorithm-reader-paths.md) | Trail search over caller incoming edges |
| [design-algorithm-relation-classes.md](design-algorithm-relation-classes.md) | `relationClasses`: the types of the grouping by a relation |
| [design-algorithm-reverse-postorder.md](design-algorithm-reverse-postorder.md) | Ordering reachable keys after their successors |
| [design-algorithm-reverse-propagation.md](design-algorithm-reverse-propagation.md) | Reverse propagation of declarations to roots |
| [design-algorithm-reverse-search.md](design-algorithm-reverse-search.md) | `boundedBackwardSearch` and `BoundedReach`: the types of the backward search |
| [design-algorithm-root-paths.md](design-algorithm-root-paths.md) | Enumeration of the paths from a start to its roots |
| [design-algorithm-sibling-order.md](design-algorithm-sibling-order.md) | Parent paths and the first pair with unequal keys |
| [design-algorithm-single-parent-chain.md](design-algorithm-single-parent-chain.md) | `SingleParentChain`: the types of the walk over single parents |
| [design-algorithm-slot-path-continuation.md](design-algorithm-slot-path-continuation.md) | Remaining slot paths after consuming owed steps |
| [design-algorithm-slot-path.md](design-algorithm-slot-path.md) | Finite path through caller-chosen slots |
| [design-algorithm-slot-walk.md](design-algorithm-slot-walk.md) | Walk over the pairs of a value and a slot |
| [design-algorithm-state-interning.md](design-algorithm-state-interning.md) | Indexed state graph built from keyed states |
| [design-algorithm-state-replay.md](design-algorithm-state-replay.md) | Advancing a set of states by one input at a time |
| [design-algorithm-state-walk.md](design-algorithm-state-walk.md) | Visiting states once per key in caller order |
| [design-algorithm-tagged-stops.md](design-algorithm-tagged-stops.md) | Stop positions traced over reader links, with the readers that reached them |
| [design-algorithm-terminal-answers.md](design-algorithm-terminal-answers.md) | Terminal answer collection and caller example |
| [design-algorithm-terminal-vertices.md](design-algorithm-terminal-vertices.md) | Yielding terminal vertices as the walk reaches them |
| [design-algorithm-three-valued-reach.md](design-algorithm-three-valued-reach.md) | `reachesOrUnknown`: the types of three-valued reachability |
| [design-algorithm-transparent-elements.md](design-algorithm-transparent-elements.md) | Element expansion by key and caller example |
| [design-algorithm-tree-fold.md](design-algorithm-tree-fold.md) | `foldTree` and `TreeFrame`: the types of the tree fold |
| [design-algorithm-version-fold.md](design-algorithm-version-fold.md) | `foldVersions` expansion and continuation |
| [design-algorithm-visible-entries.md](design-algorithm-visible-entries.md) | Emitting the entries a walk can see |
| [design-algorithm-walk.md](design-algorithm-walk.md) | Breadth-first walk and filtered reachability over caller adjacency |
| [spec-algorithm-acquisition-and-checks.md](spec-algorithm-acquisition-and-checks.md) | Minimum children, acquisition and ancestor search |
| [spec-algorithm-adjacency-by-sites.md](spec-algorithm-adjacency-by-sites.md) | Building adjacency from vertices, sites and targets |
| [spec-algorithm-ambiguous-groups.md](spec-algorithm-ambiguous-groups.md) | Members of the groups of two or more items that share a key |
| [spec-algorithm-backward-proof.md](spec-algorithm-backward-proof.md) | The backward proof that every path reaches a goal |
| [spec-algorithm-backward-targets.md](spec-algorithm-backward-targets.md) | Which targets a later jump with the same key reaches |
| [spec-algorithm-canonical-vertices.md](spec-algorithm-canonical-vertices.md) | Canonical vertices selection steps, call counts and order |
| [spec-algorithm-closure-index.md](spec-algorithm-closure-index.md) | Indexing incoming records by predecessor |
| [spec-algorithm-component-order.md](spec-algorithm-component-order.md) | Component order steps and bounds |
| [spec-algorithm-container-slots.md](spec-algorithm-container-slots.md) | Walking the slots of nested containers |
| [spec-algorithm-control-dependence.md](spec-algorithm-control-dependence.md) | Control dependence steps and bounds |
| [spec-algorithm-cycle-cut-search.md](spec-algorithm-cycle-cut-search.md) | The memoized search that cuts a cycle at its entry key |
| [spec-algorithm-depth-first-walk.md](spec-algorithm-depth-first-walk.md) | The lazy depth-first walk, unkeyed or visiting each key once |
| [spec-algorithm-distinct-links.md](spec-algorithm-distinct-links.md) | Source order and shared keys across targets |
| [spec-algorithm-edge-targets.md](spec-algorithm-edge-targets.md) | Edge selection, owner order and bounds |
| [spec-algorithm-expansion-walks.md](spec-algorithm-expansion-walks.md) | Expansion order, early exits and bounds |
| [spec-algorithm-first-marked-walk.md](spec-algorithm-first-marked-walk.md) | Keeping the first marker for each key |
| [spec-algorithm-incomplete-components.md](spec-algorithm-incomplete-components.md) | Reverse dependencies and closure |
| [spec-algorithm-insertion-propagation.md](spec-algorithm-insertion-propagation.md) | Propagating an insertion to readers |
| [spec-algorithm-keyed-lookup.md](spec-algorithm-keyed-lookup.md) | Keyed lookup steps, scan count and bounds |
| [spec-algorithm-level-reads.md](spec-algorithm-level-reads.md) | Level-by-level reads of one candidate per group |
| [spec-algorithm-loopless-paths.md](spec-algorithm-loopless-paths.md) | Loopless path search steps and bounds |
| [spec-algorithm-matching-ancestor.md](spec-algorithm-matching-ancestor.md) | Finding the first matching ancestor |
| [spec-algorithm-memoized-rewrite.md](spec-algorithm-memoized-rewrite.md) | Rewriting vertices with a cache |
| [spec-algorithm-nearest-targets.md](spec-algorithm-nearest-targets.md) | Nearest targets search steps, tie rule and bounds |
| [spec-algorithm-neighbor-grouping.md](spec-algorithm-neighbor-grouping.md) | Neighbor grouping steps and bounds |
| [spec-algorithm-nested-walk.md](spec-algorithm-nested-walk.md) | Nested list order and iterator bounds |
| [spec-algorithm-object-walk.md](spec-algorithm-object-walk.md) | Object walk steps and bounds |
| [spec-algorithm-pair-visits.md](spec-algorithm-pair-visits.md) | Pair visit order, early stop and bounds |
| [spec-algorithm-parallel-targets.md](spec-algorithm-parallel-targets.md) | Position order, parallel targets and shared search steps and bounds |
| [spec-algorithm-postorder-walk.md](spec-algorithm-postorder-walk.md) | The lazy postorder walk that visits each key once |
| [spec-algorithm-prefix-tree.md](spec-algorithm-prefix-tree.md) | Construction and reads of the shared-prefix tree |
| [spec-algorithm-reachability.md](spec-algorithm-reachability.md) | Recursive reachability steps, cache rule and bounds |
| [spec-algorithm-reachable-groups.md](spec-algorithm-reachable-groups.md) | Scanning reachable groups |
| [spec-algorithm-reader-paths.md](spec-algorithm-reader-paths.md) | Trail search steps and bounds |
| [spec-algorithm-relation-classes.md](spec-algorithm-relation-classes.md) | Grouping of items into the classes of a relation |
| [spec-algorithm-reverse-postorder.md](spec-algorithm-reverse-postorder.md) | Reverse postorder |
| [spec-algorithm-reverse-propagation.md](spec-algorithm-reverse-propagation.md) | Reverse propagation steps and bounds |
| [spec-algorithm-reverse-search.md](spec-algorithm-reverse-search.md) | Backward search with stop and admit predicates over caller adjacency |
| [spec-algorithm-root-paths.md](spec-algorithm-root-paths.md) | Root path enumeration steps and bounds |
| [spec-algorithm-sibling-order.md](spec-algorithm-sibling-order.md) | Path order, stopping conditions and read counts |
| [spec-algorithm-single-parent-chain.md](spec-algorithm-single-parent-chain.md) | The walk over single parents and its end states |
| [spec-algorithm-slot-path-continuation.md](spec-algorithm-slot-path-continuation.md) | Slot path continuation steps and bounds |
| [spec-algorithm-slot-path.md](spec-algorithm-slot-path.md) | Slot path steps and bounds |
| [spec-algorithm-slot-walk.md](spec-algorithm-slot-walk.md) | Slot walk offer, advance and drain steps and bounds |
| [spec-algorithm-state-interning.md](spec-algorithm-state-interning.md) | State indexing steps and bounds |
| [spec-algorithm-state-replay.md](spec-algorithm-state-replay.md) | Replaying inputs over a set of states |
| [spec-algorithm-state-walk.md](spec-algorithm-state-walk.md) | Walking states by key |
| [spec-algorithm-tagged-stops.md](spec-algorithm-tagged-stops.md) | Tagged stops trace steps, result fields and bounds |
| [spec-algorithm-terminal-answers.md](spec-algorithm-terminal-answers.md) | Backward search order and bounds |
| [spec-algorithm-terminal-vertices.md](spec-algorithm-terminal-vertices.md) | Finding terminal vertices on demand |
| [spec-algorithm-three-valued-reach.md](spec-algorithm-three-valued-reach.md) | Reachability that answers yes, no or unknown |
| [spec-algorithm-transparent-elements.md](spec-algorithm-transparent-elements.md) | Replacement and first occurrence order |
| [spec-algorithm-tree-fold.md](spec-algorithm-tree-fold.md) | Iterative fold of a tree of caller frames |
| [spec-algorithm-version-fold.md](spec-algorithm-version-fold.md) | Version order and deferred prior read |
| [spec-algorithm-visible-entries.md](spec-algorithm-visible-entries.md) | Visible entries in breadth-first order |
| [spec-algorithm-walk.md](spec-algorithm-walk.md) | Walk and reachability steps and bounds |
