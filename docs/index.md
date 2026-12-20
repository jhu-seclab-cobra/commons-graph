# commons-graph — directed property graph documentation

| File | Content |
|---|---|
| [concept.md](concept.md) | Scope, concept roles, scenarios and rationale |
| [model.md](model.md) | Identity, lifecycle, visibility and merge laws |
| [design-algorithm.md](design-algorithm.md) | Graph algorithm functions and callers |
| [design-algorithm-neighbor-grouping.md](design-algorithm-neighbor-grouping.md) | Distinct neighbors of each source and distinct neighbor pairs |
| [design-algorithm-object-walk.md](design-algorithm-object-walk.md) | Identity walk that collects identifiers |
| [design-algorithm-reverse-propagation.md](design-algorithm-reverse-propagation.md) | Reverse propagation of declarations to roots |
| [design-reverse-incidence.md](design-reverse-incidence.md) | Reverse incidence index types and operations |
| [design-partition-membership.md](design-partition-membership.md) | Partition membership of a request and entry order |
| [design-storage-revert-cache.md](design-storage-revert-cache.md) | Revert-aware keyed result cache |
| [design-storage-graph-cache.md](design-storage-graph-cache.md) | Graph cache directory: lock, staged export, atomic replacement |
| [design-typed-edges.md](design-typed-edges.md) | Typed edge insertion and queries selected by label |
| [design-entity.md](design-entity.md) | Bound entities and property delegates |
| [design-exact-adjacency.md](design-exact-adjacency.md) | Exact adjacency projection and attachment |
| [design-graph.md](design-graph.md) | Graph interfaces and pure merge declarations |
| [design-label.md](design-label.md) | Label hierarchy, label operations and index |
| [design-storage.md](design-storage.md) | Compatibility and typed capabilities, ownership and implementation |
| [design-storage-capabilities.md](design-storage-capabilities.md) | Guarded capability adapters and fixed compatibility snapshots |
| [design-storage-fields.md](design-storage-fields.md) | Registered fields, selected cells and captured payload boundaries |
| [design-storage-logging.md](design-storage-logging.md) | Whole-operation completion records and silent entity operations |
| [design-storage-access.md](design-storage-access.md) | Typed adjacency, Tag groups, pair lookup and encounter order |
| [design-storage-concurrency.md](design-storage-concurrency.md) | Compound operations and synchronization constraints |
| [design-storage-families.md](design-storage-families.md) | Fixed property-family declarations and layer access |
| [design-algorithm-slot-path.md](design-algorithm-slot-path.md) | Finite path through caller-chosen slots |
| [design-loop-record.md](design-loop-record.md) | Loop record data, node mapping and positional codec |
| [design-export-records.md](design-export-records.md) | Export records: edge, label order and property records, surrogate escape |
| [design-algorithm-component-order.md](design-algorithm-component-order.md) | Component placement, dependent closure and node ranking |
| [design-gaps-graph.md](design-gaps-graph.md) | Graph Open Gaps |
| [design-gaps-label.md](design-gaps-label.md) | Label Open Gaps |
| [design-gaps-storage.md](design-gaps-storage.md) | Storage Open Gaps |
| [spec-algorithm.md](spec-algorithm.md) | Components and immediate dominators |
| [spec-algorithm-neighbor-grouping.md](spec-algorithm-neighbor-grouping.md) | Neighbor grouping steps and bounds |
| [spec-algorithm-object-walk.md](spec-algorithm-object-walk.md) | Object walk steps and bounds |
| [spec-algorithm-reverse-propagation.md](spec-algorithm-reverse-propagation.md) | Reverse propagation steps and bounds |
| [spec-reverse-incidence.md](spec-reverse-incidence.md) | Record, drop and mark steps and bounds |
| [spec-partition-membership.md](spec-partition-membership.md) | Membership test and entry order steps |
| [spec-storage-revert-cache.md](spec-storage-revert-cache.md) | Cached read: completion mark, restart and revert |
| [spec-storage-graph-cache.md](spec-storage-graph-cache.md) | Locked access, staged export and publication |
| [spec-typed-edges.md](spec-typed-edges.md) | Typed edge checks, insertion and selected query steps |
| [spec-graph.md](spec-graph.md) | Edge lookup, traversal, visibility and graph ownership |
| [spec-graph-merge.md](spec-graph-merge.md) | Label, owner, property and identity merge algorithms |
| [spec-poset.md](spec-poset.md) | Label hierarchy ancestor queries |
| [spec-poset-label-index.md](spec-poset-label-index.md) | Label carrier candidates and cursor queries |
| [spec-storage.md](spec-storage.md) | Layered reads, writes, deletion, Freeze and revert |
| [spec-algorithm-slot-path.md](spec-algorithm-slot-path.md) | Slot path steps and bounds |
| [spec-algorithm-component-order.md](spec-algorithm-component-order.md) | Component order steps and bounds |
| [spec-loop-record.md](spec-loop-record.md) | Encode, decode and node mapping steps and bounds |
| [spec-export-records.md](spec-export-records.md) | Edge, label order, property and escape steps and bounds |
| [design-label-history.md](design-label-history.md) | Counted label history, collapse log and origin reads |
| [spec-label-history.md](spec-label-history.md) | Counted label history reach, visibility, write, remove and heal steps |
| [design-property-merge-operations.md](design-property-merge-operations.md) | Member merge and equal-result merge functions, options and callers |
| [spec-property-merge-operations.md](spec-property-merge-operations.md) | Member merge and equal-result merge steps and bounds |
| [design-adjacency-reads.md](design-adjacency-reads.md) | Directional edge read, endpoint snapshot and exact outgoing read |
| [spec-adjacency-reads.md](spec-adjacency-reads.md) | Incident edge, endpoint and exact outgoing read steps and bounds |
| [design-followed-steps.md](design-followed-steps.md) | Identity-following step log types, guarantees and cost |
| [spec-followed-steps.md](spec-followed-steps.md) | Record and follow steps, invariants and bounds |
| [design-framed-digest.md](design-framed-digest.md) | Framed digest of parts and the file parts of a path |
| [spec-framed-digest.md](spec-framed-digest.md) | Framed digest steps and bounds |
| [design-metadata-counters.md](design-metadata-counters.md) | Metadata counters with a largest-count law |
| [spec-metadata-counters.md](spec-metadata-counters.md) | Counter read, raise and merge steps |
| [design-thread-scoped-value.md](design-thread-scoped-value.md) | Value scoped to the calling thread |
| [design-algorithm-loopless-paths.md](design-algorithm-loopless-paths.md) | Loopless path search over indexed adjacency |
| [spec-algorithm-loopless-paths.md](spec-algorithm-loopless-paths.md) | Loopless path search steps and bounds |
| [design-algorithm-walk.md](design-algorithm-walk.md) | Breadth-first walk and filtered reachability over caller adjacency |
| [spec-algorithm-walk.md](spec-algorithm-walk.md) | Walk and reachability steps and bounds |
| [design-algorithm-slot-walk.md](design-algorithm-slot-walk.md) | Walk over the pairs of a value and a slot |
| [spec-algorithm-slot-walk.md](spec-algorithm-slot-walk.md) | Slot walk offer, advance and drain steps and bounds |
| [design-algorithm-root-paths.md](design-algorithm-root-paths.md) | Enumeration of the paths from a start to its roots |
| [spec-algorithm-root-paths.md](spec-algorithm-root-paths.md) | Root path enumeration steps and bounds |
| [design-keyed-index.md](design-keyed-index.md) | Keyed index and slot cache that reuse entries of followed stored lists |
| [spec-keyed-index.md](spec-keyed-index.md) | Keyed index and slot cache steps and invariants |
| [design-captured-history.md](design-captured-history.md) | Single-label history and replay of a stored history by label |
| [spec-captured-history.md](spec-captured-history.md) | Captured history replay steps and invariants |
| [design-storage-buffer-scope.md](design-storage-buffer-scope.md) | Scoped write buffer execution and supplier observation |
| [spec-storage-buffer-scope.md](spec-storage-buffer-scope.md) | Scoped write buffer and supplier observation steps and invariants |
| [design-indexed-roots.md](design-indexed-roots.md) | Root numbers, root IDs and paths kept in storage metadata |
| [spec-indexed-roots.md](spec-indexed-roots.md) | Indexed roots add and lookup steps and invariants |
| [design-label-records.md](design-label-records.md) | Label entry and collapse log codecs and implied edge labels |
| [spec-label-records.md](spec-label-records.md) | Label record encode, decode and implied label steps |
| [design-label-claim.md](design-label-claim.md) | Derived label names and the claim of a child label |
| [spec-label-claim.md](spec-label-claim.md) | Derived label and child claim steps and invariants |
| [design-inheritance-order.md](design-inheritance-order.md) | Inheritance order of a label over its ancestors |
| [spec-inheritance-order.md](spec-inheritance-order.md) | Inheritance order steps and bounds |
| [design-algorithm-reader-paths.md](design-algorithm-reader-paths.md) | Trail search over caller incoming edges |
| [spec-algorithm-reader-paths.md](spec-algorithm-reader-paths.md) | Trail search steps and bounds |
| [design-algorithm-state-interning.md](design-algorithm-state-interning.md) | Indexed state graph built from keyed states |
| [spec-algorithm-state-interning.md](spec-algorithm-state-interning.md) | State indexing steps and bounds |
| [design-algorithm-slot-path-continuation.md](design-algorithm-slot-path-continuation.md) | Remaining slot paths after consuming owed steps |
| [spec-algorithm-slot-path-continuation.md](spec-algorithm-slot-path-continuation.md) | Slot path continuation steps and bounds |
| [design-buffer-ownership.md](design-buffer-ownership.md) | Buffer runs of an owner and the publication guard |
| [spec-buffer-ownership.md](spec-buffer-ownership.md) | Buffer run and publication guard steps and invariants |
| [design-observed-images.md](design-observed-images.md) | Reads that report each observed node and edge image |
| [spec-observed-images.md](spec-observed-images.md) | Observed read and image capture steps and invariants |
| [design-node-interning.md](design-node-interning.md) | Lookup or creation of a node under a stable key |
| [spec-node-interning.md](spec-node-interning.md) | Node interning steps and invariants |
| [design-algorithm-control-dependence.md](design-algorithm-control-dependence.md) | Control dependence pairs of a flow graph with one exit |
| [spec-algorithm-control-dependence.md](spec-algorithm-control-dependence.md) | Control dependence steps and bounds |
| [design-algorithm-parallel-targets.md](design-algorithm-parallel-targets.md) | Parallel target grouping, position order and shared target search |
| [spec-algorithm-parallel-targets.md](spec-algorithm-parallel-targets.md) | Position order, parallel targets and shared search steps and bounds |
| [design-typed-edge-payloads.md](design-typed-edge-payloads.md) | Typed edge lookup or insertion, with and without a payload |
| [spec-typed-edge-payloads.md](spec-typed-edge-payloads.md) | Typed edge insertion steps and invariants |
| [design-edge-type-property.md](design-edge-type-property.md) | Assignment of the type property of an edge |
| [spec-edge-type-property.md](spec-edge-type-property.md) | Edge type assignment steps and invariants |
| [design-label-path-index.md](design-label-path-index.md) | Bidirectional many-to-one index between entered labels and path labels |
| [spec-label-path-index.md](spec-label-path-index.md) | Label path index add, lookup, clear steps and invariants |
| [design-parent-chain.md](design-parent-chain.md) | Memoized parent search and walks over a parent chain |
| [spec-parent-chain.md](spec-parent-chain.md) | Parent search and parent walk steps and bounds |
| [design-ranked-selection.md](design-ranked-selection.md) | Selection of the least-ranked record and ranked rows |
| [spec-ranked-selection.md](spec-ranked-selection.md) | Ranked selection steps and invariants |
| [design-supplied-edge-walk.md](design-supplied-edge-walk.md) | Lazy tag-filtered supplied edge walk with deferred contents reads |
| [spec-supplied-edge-walk.md](spec-supplied-edge-walk.md) | Supplied edge walk steps, order invariants and bounds |
| [design-counted-pair-field.md](design-counted-pair-field.md) | Counted pair field over stored trees |
| [spec-counted-pair-field.md](spec-counted-pair-field.md) | Counted pair prepend, encode, decode and reference steps |
| [design-cell-address.md](design-cell-address.md) | Cell coordinates of length-prefixed cell names |
| [spec-cell-address.md](spec-cell-address.md) | Cell name encode and decode steps and invariants |
| [design-cell-selection.md](design-cell-selection.md) | Cell selection over one indexed family |
| [spec-cell-selection.md](spec-cell-selection.md) | Cell select, row, collect and complete steps |
| [design-typed-edge-check.md](design-typed-edge-check.md) | Existing typed edge and endpoint validation against a kind |
| [spec-typed-edge-check.md](spec-typed-edge-check.md) | Existing typed edge validation steps and invariants |
| [design-ordered-children.md](design-ordered-children.md) | Ordered child endpoint reads by caller ordinal, with and without ordinals |
| [spec-ordered-children.md](spec-ordered-children.md) | Ordered child selection, stable sort and resolution steps and bounds |
| [design-closures.md](design-closures.md) | Closure over a neighbor function, member leaf walk and memoized backward search |
| [spec-closures.md](spec-closures.md) | Closure, member leaf walk and backward search steps, invariants and bounds |
| [design-layer-precedence.md](design-layer-precedence.md) | Open regions of a traversal, edge selection by layer and context ranks |
| [spec-layer-precedence.md](spec-layer-precedence.md) | Open region coverage, layer selection and context rank steps and invariants |
| [design-algorithm-component-classification.md](design-algorithm-component-classification.md) | Component classification over an unclassified predecessor closure |
| [design-indexed-prepend.md](design-indexed-prepend.md) | One list entry written, then the stored value followed by an index |
| [spec-indexed-prepend.md](spec-indexed-prepend.md) | Indexed prepend steps, invariants and failure on a missing value |
| [design-cell-publication.md](design-cell-publication.md) | A changed cell written with its anchor and its root recorded |
| [spec-cell-publication.md](spec-cell-publication.md) | Cell publication steps, write count and callback order |
| [design-anchored-id-list.md](design-anchored-id-list.md) | A nonempty ordered list of node IDs and one anchor node ID stored as one value |
| [spec-anchored-id-list.md](spec-anchored-id-list.md) | Anchored ID list encoding, decoding and malformed input |
| [design-algorithm-keyed-lookup.md](design-algorithm-keyed-lookup.md) | A per-key lookup served by a direct read or by one scan indexed by key |
| [spec-algorithm-keyed-lookup.md](spec-algorithm-keyed-lookup.md) | Keyed lookup steps, scan count and bounds |
| [design-algorithm-reachability.md](design-algorithm-reachability.md) | A cached reachability search that answers recursive requests |
| [spec-algorithm-reachability.md](spec-algorithm-reachability.md) | Recursive reachability steps, cache rule and bounds |
| [design-algorithm-nearest-targets.md](design-algorithm-nearest-targets.md) | Distances and next steps from every node to its nearest target |
| [spec-algorithm-nearest-targets.md](spec-algorithm-nearest-targets.md) | Nearest targets search steps, tie rule and bounds |
| [design-algorithm-tagged-stops.md](design-algorithm-tagged-stops.md) | Stop positions traced over reader links, with the readers that reached them |
| [spec-algorithm-tagged-stops.md](spec-algorithm-tagged-stops.md) | Tagged stops trace steps, result fields and bounds |
| [design-transparent-joins.md](design-transparent-joins.md) | Members expanded through the members a caller marks transparent |
| [spec-transparent-joins.md](spec-transparent-joins.md) | Transparent member expansion steps, test count and bounds |
| [design-positive-search.md](design-positive-search.md) | A breadth-first search for a match at least one step from the start |
| [spec-positive-search.md](spec-positive-search.md) | Positive-length search steps, call order and bounds |
| [design-algorithm-canonical-vertices.md](design-algorithm-canonical-vertices.md) | One vertex kept per identity, in a stable key order |
| [spec-algorithm-canonical-vertices.md](spec-algorithm-canonical-vertices.md) | Canonical vertices selection steps, call counts and order |
| [design-algorithm-pair-visits.md](design-algorithm-pair-visits.md) | Visits of each eligible item with the later eligible items and every other item |
| [spec-algorithm-pair-visits.md](spec-algorithm-pair-visits.md) | Pair visit order, early stop and bounds |
| [design-parent-claim.md](design-parent-claim.md) | A poset view whose parents are written once and never replaced |
| [spec-parent-claim.md](spec-parent-claim.md) | Parent claim write rule, equal repeat and failure |
| [design-label-chain-index.md](design-label-chain-index.md) | Values keyed by key and label, read from the nearest label on one named parent chain |
| [spec-label-chain-index.md](spec-label-chain-index.md) | Label chain index operations, walk steps and bounds |
| [design-algorithm-adjacency-by-sites.md](design-algorithm-adjacency-by-sites.md) | `adjacencyBySites`: the types of the projection from vertices through sites to targets |
| [spec-algorithm-adjacency-by-sites.md](spec-algorithm-adjacency-by-sites.md) | The two-step projection of a vertex-to-site-to-target relation to an adjacency map |
| [design-storage-cell-grouping.md](design-storage-cell-grouping.md) | `ContentMap.groupCells`: the types of the grouping over one indexed property family |
| [spec-storage-cell-grouping.md](spec-storage-cell-grouping.md) | One scan of a row that groups the accepted cells of a family by derived keys in encounter order |
| [design-source-key-index.md](design-source-key-index.md) | `indexSourcesByKey`: the types of the index from record keys to sources |
| [spec-source-key-index.md](spec-source-key-index.md) | The build of the map from each eligible record key to the insertion-ordered set of its sources |
| [design-last-pair-cache.md](design-last-pair-cache.md) | `LastPairCache`: a cache of values by key pair |
| [spec-last-pair-cache.md](spec-last-pair-cache.md) | The last-pair fast path in front of the shared nested map |
| [design-edge-removal.md](design-edge-removal.md) | `removeEdges`: the function that removes the accepted Edges of one sequence |
| [spec-edge-removal.md](spec-edge-removal.md) | Removal of the Edges a test accepts from a snapshot of the accepted Edges |
| [design-wrapped-graph-reads.md](design-wrapped-graph-reads.md) | `WrappedGraphReads`: the structural reads of a graph with wrapped entities |
| [spec-wrapped-graph-reads.md](spec-wrapped-graph-reads.md) | Reads whose returned entities and predicate inputs are wrappers, never entities of the graph |
| [design-exact-attachment.md](design-exact-attachment.md) | `supportsExactAttachment` and `attachExactOrNull`: extensions of `IStorage` |
| [spec-exact-attachment.md](spec-exact-attachment.md) | Attachment of a child under an exact key when the storage supports it |
| [design-algorithm-reverse-search.md](design-algorithm-reverse-search.md) | `boundedBackwardSearch` and `BoundedReach`: the types of the backward search |
| [spec-algorithm-reverse-search.md](spec-algorithm-reverse-search.md) | Backward search with stop and admit predicates over caller adjacency |
| [design-algorithm-tree-fold.md](design-algorithm-tree-fold.md) | `foldTree` and `TreeFrame`: the types of the tree fold |
| [spec-algorithm-tree-fold.md](spec-algorithm-tree-fold.md) | Iterative fold of a tree of caller frames |
| [design-algorithm-level-reads.md](design-algorithm-level-reads.md) | `readLevels`: the types of the level reads |
| [spec-algorithm-level-reads.md](spec-algorithm-level-reads.md) | Level-by-level reads of one candidate per group |
| [design-rival-label-filter.md](design-rival-label-filter.md) | `onlyRivalLabels`: the types of the rival label filter |
| [spec-rival-label-filter.md](spec-rival-label-filter.md) | The test for rival-only labels over caller keys and labels |
| [design-label-partition-descendants.md](design-label-partition-descendants.md) | `partitionDescendants`: the types of the descendant filter |
| [spec-label-partition-descendants.md](spec-label-partition-descendants.md) | Selection of the strict descendants in one partition from a sequence of labeled items |
| [design-label-group-membership.md](design-label-group-membership.md) | `groupMembership`: the types of the memoized group projection |
| [spec-label-group-membership.md](spec-label-group-membership.md) | The cached test of group membership over labels |
| [design-grouped-edge-read.md](design-grouped-edge-read.md) | The grouped edge read on `IStorage` |
| [spec-grouped-edge-read.md](spec-grouped-edge-read.md) | The choice between an indexed Tag group read and a filtered full read |
| [design-positioned-tag-codec.md](design-positioned-tag-codec.md) | `PositionedTagCodec`: the text codec of up to two `NodeID` endpoints |
| [spec-positioned-tag-codec.md](spec-positioned-tag-codec.md) | Length-prefixed framing and the endpoint encoding |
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
| [impl.md](impl.md) | External APIs and dependency coordinates |
| [glossary/index.md](glossary/index.md) | Established terms and their entry files |
| [llms.txt](llms.txt) | Agent-facing documentation entry point |
| [llms/index.md](llms/index.md) | Usage pages and generated aggregate |
| [references.bib](references.bib) | Bibliography |
