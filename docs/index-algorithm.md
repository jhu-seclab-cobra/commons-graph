# commons-graph — graph algorithm pages

| File | Content |
|---|---|
| [design-algorithm-neighbor-grouping.md](design-algorithm-neighbor-grouping.md) | Distinct neighbors of each source and distinct neighbor pairs |
| [design-algorithm-object-walk.md](design-algorithm-object-walk.md) | Identity walk that collects identifiers |
| [design-algorithm-reverse-propagation.md](design-algorithm-reverse-propagation.md) | Reverse propagation of declarations to roots |
| [design-algorithm-slot-path.md](design-algorithm-slot-path.md) | Finite path through caller-chosen slots |
| [design-algorithm-component-order.md](design-algorithm-component-order.md) | Component placement, dependent closure and node ranking |
| [spec-algorithm-neighbor-grouping.md](spec-algorithm-neighbor-grouping.md) | Neighbor grouping steps and bounds |
| [spec-algorithm-object-walk.md](spec-algorithm-object-walk.md) | Object walk steps and bounds |
| [spec-algorithm-reverse-propagation.md](spec-algorithm-reverse-propagation.md) | Reverse propagation steps and bounds |
| [spec-algorithm-slot-path.md](spec-algorithm-slot-path.md) | Slot path steps and bounds |
| [spec-algorithm-component-order.md](spec-algorithm-component-order.md) | Component order steps and bounds |
| [design-algorithm-loopless-paths.md](design-algorithm-loopless-paths.md) | Loopless path search over indexed adjacency |
| [spec-algorithm-loopless-paths.md](spec-algorithm-loopless-paths.md) | Loopless path search steps and bounds |
| [design-algorithm-walk.md](design-algorithm-walk.md) | Breadth-first walk and filtered reachability over caller adjacency |
| [spec-algorithm-walk.md](spec-algorithm-walk.md) | Walk and reachability steps and bounds |
| [design-algorithm-slot-walk.md](design-algorithm-slot-walk.md) | Walk over the pairs of a value and a slot |
| [spec-algorithm-slot-walk.md](spec-algorithm-slot-walk.md) | Slot walk offer, advance and drain steps and bounds |
| [design-algorithm-root-paths.md](design-algorithm-root-paths.md) | Enumeration of the paths from a start to its roots |
| [spec-algorithm-root-paths.md](spec-algorithm-root-paths.md) | Root path enumeration steps and bounds |
| [design-algorithm-reader-paths.md](design-algorithm-reader-paths.md) | Trail search over caller incoming edges |
| [spec-algorithm-reader-paths.md](spec-algorithm-reader-paths.md) | Trail search steps and bounds |
| [design-algorithm-state-interning.md](design-algorithm-state-interning.md) | Indexed state graph built from keyed states |
| [spec-algorithm-state-interning.md](spec-algorithm-state-interning.md) | State indexing steps and bounds |
| [design-algorithm-slot-path-continuation.md](design-algorithm-slot-path-continuation.md) | Remaining slot paths after consuming owed steps |
| [spec-algorithm-slot-path-continuation.md](spec-algorithm-slot-path-continuation.md) | Slot path continuation steps and bounds |
| [design-algorithm-control-dependence.md](design-algorithm-control-dependence.md) | Control dependence pairs of a flow graph with one exit |
| [spec-algorithm-control-dependence.md](spec-algorithm-control-dependence.md) | Control dependence steps and bounds |
| [design-algorithm-parallel-targets.md](design-algorithm-parallel-targets.md) | Parallel target grouping, position order and shared target search |
| [spec-algorithm-parallel-targets.md](spec-algorithm-parallel-targets.md) | Position order, parallel targets and shared search steps and bounds |
| [design-algorithm-component-classification.md](design-algorithm-component-classification.md) | Component classification over an unclassified predecessor closure |
| [design-algorithm-keyed-lookup.md](design-algorithm-keyed-lookup.md) | A per-key lookup served by a direct read or by one scan indexed by key |
| [spec-algorithm-keyed-lookup.md](spec-algorithm-keyed-lookup.md) | Keyed lookup steps, scan count and bounds |
| [design-algorithm-reachability.md](design-algorithm-reachability.md) | A cached reachability search that answers recursive requests |
| [spec-algorithm-reachability.md](spec-algorithm-reachability.md) | Recursive reachability steps, cache rule and bounds |
| [design-algorithm-nearest-targets.md](design-algorithm-nearest-targets.md) | Distances and next steps from every node to its nearest target |
| [spec-algorithm-nearest-targets.md](spec-algorithm-nearest-targets.md) | Nearest targets search steps, tie rule and bounds |
| [design-algorithm-tagged-stops.md](design-algorithm-tagged-stops.md) | Stop positions traced over reader links, with the readers that reached them |
| [spec-algorithm-tagged-stops.md](spec-algorithm-tagged-stops.md) | Tagged stops trace steps, result fields and bounds |
| [design-algorithm-canonical-vertices.md](design-algorithm-canonical-vertices.md) | One vertex kept per identity, in a stable key order |
| [spec-algorithm-canonical-vertices.md](spec-algorithm-canonical-vertices.md) | Canonical vertices selection steps, call counts and order |
| [design-algorithm-pair-visits.md](design-algorithm-pair-visits.md) | Visits of each eligible item with the later eligible items and every other item |
| [spec-algorithm-pair-visits.md](spec-algorithm-pair-visits.md) | Pair visit order, early stop and bounds |
| [design-algorithm-adjacency-by-sites.md](design-algorithm-adjacency-by-sites.md) | `adjacencyBySites`: the types of the projection from vertices through sites to targets |
| [spec-algorithm-adjacency-by-sites.md](spec-algorithm-adjacency-by-sites.md) | The two-step projection of a vertex-to-site-to-target relation to an adjacency map |
| [design-algorithm-reverse-search.md](design-algorithm-reverse-search.md) | `boundedBackwardSearch` and `BoundedReach`: the types of the backward search |
| [spec-algorithm-reverse-search.md](spec-algorithm-reverse-search.md) | Backward search with stop and admit predicates over caller adjacency |
| [design-algorithm-tree-fold.md](design-algorithm-tree-fold.md) | `foldTree` and `TreeFrame`: the types of the tree fold |
| [spec-algorithm-tree-fold.md](spec-algorithm-tree-fold.md) | Iterative fold of a tree of caller frames |
| [design-algorithm-level-reads.md](design-algorithm-level-reads.md) | `readLevels`: the types of the level reads |
| [spec-algorithm-level-reads.md](spec-algorithm-level-reads.md) | Level-by-level reads of one candidate per group |
| [design-algorithm-prefix-tree.md](design-algorithm-prefix-tree.md) | `PrefixShape`, `PrefixTree`: the types of the shared-prefix tree |
| [spec-algorithm-prefix-tree.md](spec-algorithm-prefix-tree.md) | Construction and reads of the shared-prefix tree |
| [design-algorithm-relation-classes.md](design-algorithm-relation-classes.md) | `relationClasses`: the types of the grouping by a relation |
| [spec-algorithm-relation-classes.md](spec-algorithm-relation-classes.md) | Grouping of items into the classes of a relation |
| [design-algorithm-single-parent-chain.md](design-algorithm-single-parent-chain.md) | `SingleParentChain`: the types of the walk over single parents |
| [spec-algorithm-single-parent-chain.md](spec-algorithm-single-parent-chain.md) | The walk over single parents and its end states |
| [design-algorithm-backward-proof.md](design-algorithm-backward-proof.md) | `provesBackwardToGoal`: the types of the backward proof |
| [spec-algorithm-backward-proof.md](spec-algorithm-backward-proof.md) | The backward proof that every path reaches a goal |
| [design-algorithm-three-valued-reach.md](design-algorithm-three-valued-reach.md) | `reachesOrUnknown`: the types of three-valued reachability |
| [spec-algorithm-three-valued-reach.md](spec-algorithm-three-valued-reach.md) | Reachability that answers yes, no or unknown |
| [design-algorithm-ambiguous-groups.md](design-algorithm-ambiguous-groups.md) | `ambiguousGroupMembers`: the types of the ambiguous group selection |
| [spec-algorithm-ambiguous-groups.md](spec-algorithm-ambiguous-groups.md) | Members of the groups of two or more items that share a key |
| [design-algorithm-depth-first-walk.md](design-algorithm-depth-first-walk.md) | `depthFirstSequence`: the types of the depth-first walk |
| [spec-algorithm-depth-first-walk.md](spec-algorithm-depth-first-walk.md) | The lazy depth-first walk, unkeyed or visiting each key once |
| [design-algorithm-cycle-cut-search.md](design-algorithm-cycle-cut-search.md) | `CycleCutSearch`: the types of the cycle-cut search |
| [spec-algorithm-cycle-cut-search.md](spec-algorithm-cycle-cut-search.md) | The memoized search that cuts a cycle at its entry key |
| [design-algorithm-postorder-walk.md](design-algorithm-postorder-walk.md) | `postorderSequence`: the types of the postorder walk |
| [spec-algorithm-postorder-walk.md](spec-algorithm-postorder-walk.md) | The lazy postorder walk that visits each key once |
| [design-algorithm-backward-targets.md](design-algorithm-backward-targets.md) | `backwardTargets`: the types of the backward target test |
| [spec-algorithm-backward-targets.md](spec-algorithm-backward-targets.md) | Which targets a later jump with the same key reaches |
| [design-algorithm-terminal-answers.md](design-algorithm-terminal-answers.md) | `collectTerminalAnswers`: the types of the terminal answer collection |
| [spec-algorithm-terminal-answers.md](spec-algorithm-terminal-answers.md) | The backward search that collects distinct terminal answers |
| [design-algorithm-transparent-elements.md](design-algorithm-transparent-elements.md) | The types of the element expansion by key |
| [spec-algorithm-transparent-elements.md](spec-algorithm-transparent-elements.md) | Replacement of transparent elements in first-occurrence order |
| [design-algorithm-edge-targets.md](design-algorithm-edge-targets.md) | Targets by endpoint key and owners by target |
| [spec-algorithm-edge-targets.md](spec-algorithm-edge-targets.md) | Edge selection, owner order and bounds |
| [design-algorithm-nested-walk.md](design-algorithm-nested-walk.md) | `walkNested` item and exit events |
| [spec-algorithm-nested-walk.md](spec-algorithm-nested-walk.md) | Nested list order and iterator bounds |
| [design-algorithm-version-fold.md](design-algorithm-version-fold.md) | `foldVersions` expansion and continuation |
| [spec-algorithm-version-fold.md](spec-algorithm-version-fold.md) | Version order and deferred prior read |
| [design-algorithm-incomplete-components.md](design-algorithm-incomplete-components.md) | `incompleteComponents` inputs and result |
| [spec-algorithm-incomplete-components.md](spec-algorithm-incomplete-components.md) | Reverse dependencies and closure |
| [design-algorithm-distinct-links.md](design-algorithm-distinct-links.md) | Linking the first source of each eligible key |
| [spec-algorithm-distinct-links.md](spec-algorithm-distinct-links.md) | Source order and shared keys across targets |
| [design-algorithm-memoized-rewrite.md](design-algorithm-memoized-rewrite.md) | Reusing the rewrite of a completed vertex |
| [spec-algorithm-memoized-rewrite.md](spec-algorithm-memoized-rewrite.md) | Rewriting vertices with a cache |
| [design-algorithm-terminal-vertices.md](design-algorithm-terminal-vertices.md) | Yielding terminal vertices as the walk reaches them |
| [spec-algorithm-terminal-vertices.md](spec-algorithm-terminal-vertices.md) | Finding terminal vertices on demand |
| [design-algorithm-visible-entries.md](design-algorithm-visible-entries.md) | Emitting the entries a walk can see |
| [spec-algorithm-visible-entries.md](spec-algorithm-visible-entries.md) | Visible entries in breadth-first order |
| [design-algorithm-reachable-groups.md](design-algorithm-reachable-groups.md) | Scanning groups until one fails or one is reached |
| [spec-algorithm-reachable-groups.md](spec-algorithm-reachable-groups.md) | Scanning reachable groups |
| [design-algorithm-reverse-postorder.md](design-algorithm-reverse-postorder.md) | Ordering reachable keys after their successors |
| [spec-algorithm-reverse-postorder.md](spec-algorithm-reverse-postorder.md) | Reverse postorder |
| [design-algorithm-state-walk.md](design-algorithm-state-walk.md) | Visiting states once per key in caller order |
| [spec-algorithm-state-walk.md](spec-algorithm-state-walk.md) | Walking states by key |
| [design-algorithm-acquisition-and-checks.md](design-algorithm-acquisition-and-checks.md) | Checking a child count, acquiring a value and finding an ancestor |
| [spec-algorithm-acquisition-and-checks.md](spec-algorithm-acquisition-and-checks.md) | Minimum children, acquisition and ancestor search |
| [design-algorithm-container-slots.md](design-algorithm-container-slots.md) | Binding nested slots in breadth-first order |
| [spec-algorithm-container-slots.md](spec-algorithm-container-slots.md) | Walking the slots of nested containers |
| [design-algorithm-closure-index.md](design-algorithm-closure-index.md) | Grouping incoming records under their predecessor |
| [spec-algorithm-closure-index.md](spec-algorithm-closure-index.md) | Indexing incoming records by predecessor |
| [design-algorithm-matching-ancestor.md](design-algorithm-matching-ancestor.md) | Matching adjacent items on a parent chain |
| [spec-algorithm-matching-ancestor.md](spec-algorithm-matching-ancestor.md) | Finding the first matching ancestor |
| [design-algorithm-state-replay.md](design-algorithm-state-replay.md) | Advancing a set of states by one input at a time |
| [spec-algorithm-state-replay.md](spec-algorithm-state-replay.md) | Replaying inputs over a set of states |
| [design-algorithm-first-marked-walk.md](design-algorithm-first-marked-walk.md) | Walking incoming markers and keeping the first per key |
| [spec-algorithm-first-marked-walk.md](spec-algorithm-first-marked-walk.md) | Keeping the first marker for each key |
| [design-algorithm-insertion-propagation.md](design-algorithm-insertion-propagation.md) | Passing each new insertion on to its readers |
| [spec-algorithm-insertion-propagation.md](spec-algorithm-insertion-propagation.md) | Propagating an insertion to readers |
| [design-algorithm-expansion-walks.md](design-algorithm-expansion-walks.md) | Distinct leaves, reached projections and tree validation |
| [spec-algorithm-expansion-walks.md](spec-algorithm-expansion-walks.md) | Expansion order, early exits and bounds |
| [design-algorithm-sibling-order.md](design-algorithm-sibling-order.md) | Parent paths and the first pair with unequal keys |
| [spec-algorithm-sibling-order.md](spec-algorithm-sibling-order.md) | Path order, stopping conditions and read counts |
