# commons-graph — directed property graph documentation

| File | Content |
|---|---|
| [concept.md](concept.md) | Scope, concept roles, scenarios and rationale |
| [model.md](model.md) | Identity, lifecycle, visibility and merge laws |
| [design-algorithm.md](design-algorithm.md) | Graph algorithm functions and callers |
| [index-algorithm.md](index-algorithm.md) | Design and specification pages of the graph algorithm functions |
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
| [design-loop-record.md](design-loop-record.md) | Loop record data, node mapping and positional codec |
| [design-export-records.md](design-export-records.md) | Export records: edge, label order and property records, surrogate escape |
| [design-gaps-graph.md](design-gaps-graph.md) | Graph Open Gaps |
| [design-gaps-label.md](design-gaps-label.md) | Label Open Gaps |
| [design-gaps-storage.md](design-gaps-storage.md) | Storage Open Gaps |
| [spec-algorithm.md](spec-algorithm.md) | Components and immediate dominators |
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
| [design-buffer-ownership.md](design-buffer-ownership.md) | Buffer runs of an owner and the publication guard |
| [spec-buffer-ownership.md](spec-buffer-ownership.md) | Buffer run and publication guard steps and invariants |
| [design-observed-images.md](design-observed-images.md) | Reads that report each observed node and edge image |
| [spec-observed-images.md](spec-observed-images.md) | Observed read and image capture steps and invariants |
| [design-node-interning.md](design-node-interning.md) | Lookup or creation of a node under a stable key |
| [spec-node-interning.md](spec-node-interning.md) | Node interning steps and invariants |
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
| [design-indexed-prepend.md](design-indexed-prepend.md) | One list entry written, then the stored value followed by an index |
| [spec-indexed-prepend.md](spec-indexed-prepend.md) | Indexed prepend steps, invariants and failure on a missing value |
| [design-cell-publication.md](design-cell-publication.md) | A changed cell written with its anchor and its root recorded |
| [spec-cell-publication.md](spec-cell-publication.md) | Cell publication steps, write count and callback order |
| [design-anchored-id-list.md](design-anchored-id-list.md) | A nonempty ordered list of node IDs and one anchor node ID stored as one value |
| [spec-anchored-id-list.md](spec-anchored-id-list.md) | Anchored ID list encoding, decoding and malformed input |
| [design-transparent-joins.md](design-transparent-joins.md) | Members expanded through the members a caller marks transparent |
| [spec-transparent-joins.md](spec-transparent-joins.md) | Transparent member expansion steps, test count and bounds |
| [design-positive-search.md](design-positive-search.md) | A breadth-first search for a match at least one step from the start |
| [spec-positive-search.md](spec-positive-search.md) | Positive-length search steps, call order and bounds |
| [design-parent-claim.md](design-parent-claim.md) | A poset view whose parents are written once and never replaced |
| [spec-parent-claim.md](spec-parent-claim.md) | Parent claim write rule, equal repeat and failure |
| [design-label-chain-index.md](design-label-chain-index.md) | Values keyed by key and label, read from the nearest label on one named parent chain |
| [spec-label-chain-index.md](spec-label-chain-index.md) | Label chain index operations, walk steps and bounds |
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
| [design-pending-annotation.md](design-pending-annotation.md) | `PendingAnnotation`: one value held for the next Edge write from a source |
| [spec-pending-annotation.md](spec-pending-annotation.md) | Pending annotation start, take, save and restore steps and the annotated Edge write |
| [design-labeled-sources.md](design-labeled-sources.md) | `labeledSources`: the types of the source and label pairs |
| [spec-labeled-sources.md](spec-labeled-sources.md) | Pairs of a source and a label of incoming Edges |
| [design-metadata-sequence.md](design-metadata-sequence.md) | `MetadataSequence`: a formatted sequence kept in storage metadata |
| [spec-metadata-sequence.md](spec-metadata-sequence.md) | Metadata sequence next and saved count steps |
| [design-numeric-id-order.md](design-numeric-id-order.md) | `numericIdOrder`: the comparator of IDs by numeric suffix |
| [spec-numeric-id-order.md](spec-numeric-id-order.md) | Numeric ID order comparison steps |
| [design-unordered-pair.md](design-unordered-pair.md) | `UnorderedPair`: two distinct values compared and hashed in either order |
| [spec-unordered-pair.md](spec-unordered-pair.md) | Order-free equality and the sum-plus-product hash of a pair |
| [design-agreed-value.md](design-agreed-value.md) | `agreedValue`: the one value a projection gives on every element |
| [spec-agreed-value.md](spec-agreed-value.md) | The loop that returns the agreed value or null |
| [design-nullable-get-or-put.md](design-nullable-get-or-put.md) | `getOrPutNullable`: a map read that keeps a null result |
| [spec-nullable-get-or-put.md](spec-nullable-get-or-put.md) | The presence test and store behind the null-keeping read |
| [design-qualified-keys.md](design-qualified-keys.md) | `QualifiedTags`: a fixed-width qualifier after a separator in a tag |
| [spec-qualified-keys.md](spec-qualified-keys.md) | Join, split and rename steps of a qualified tag |
| [design-position-index.md](design-position-index.md) | `PositionIndex` and `labelsByLayer`: grouped outgoing read and layer of a label |
| [spec-position-index.md](spec-position-index.md) | Grouped read, cached selection and layer steps |
| [design-row-ownership.md](design-row-ownership.md) | `holdsRow`: the types of the row ownership test |
| [spec-row-ownership.md](spec-row-ownership.md) | Whether a graph holds the storage row of a node |
| [design-role-lookup.md](design-role-lookup.md) | `RoleLookup`, `RoleMatch`: the types of the role lookup |
| [spec-role-lookup.md](spec-role-lookup.md) | The remembered lookup of the owner and role at a position |
| [design-frozen-adoption.md](design-frozen-adoption.md) | Parent and writer adoption from a frozen row |
| [spec-frozen-adoption.md](spec-frozen-adoption.md) | Own counts and distinct matching writers |
| [design-collapse-carriers.md](design-collapse-carriers.md) | Carrier scans and earlier arrivals |
| [spec-collapse-carriers.md](spec-collapse-carriers.md) | Cursor and breadth-first arrival walk |
| [design-collapse-views.md](design-collapse-views.md) | Per-run views and visible origins |
| [spec-collapse-views.md](spec-collapse-views.md) | View reuse, moves, cut repair and replay |
| [design-snapshot-log.md](design-snapshot-log.md) | Ordered snapshots by point |
| [spec-snapshot-log.md](spec-snapshot-log.md) | Recording and reading distinct label and key lists |
| [design-metadata-adoption.md](design-metadata-adoption.md) | Checking a metadata entry on open |
| [spec-metadata-adoption.md](spec-metadata-adoption.md) | Adoption, refusal and rewriting a match |
| [design-loop-record-operations.md](design-loop-record-operations.md) | Reading loop references and replacing back edges |
| [spec-loop-record-operations.md](spec-loop-record-operations.md) | Listing references and replacing the back edges of a loop record |
| [design-ranked-merge.md](design-ranked-merge.md) | Keeping the higher-ranked property value |
| [spec-ranked-merge.md](spec-ranked-merge.md) | Property merge by rank |
| [design-set-addition.md](design-set-addition.md) | Rechecking membership before a stored set grows |
| [spec-set-addition.md](spec-set-addition.md) | Adding a member to a stored set |
| [design-minimum-counts.md](design-minimum-counts.md) | Selecting the keys with the lowest count |
| [spec-minimum-counts.md](spec-minimum-counts.md) | Minimum counts by key |
| [design-label-lookups.md](design-label-lookups.md) | Resolving a label ID, a present parent and the first group in order |
| [spec-label-lookups.md](spec-label-lookups.md) | Label ID, parent and ordered group lookups |
| [impl.md](impl.md) | External APIs and dependency coordinates |
| [glossary/index.md](glossary/index.md) | Established terms and their entry files |
| [llms.txt](llms.txt) | Agent-facing documentation entry point |
| [llms/index.md](llms/index.md) | Usage pages and generated aggregate |
| [references.bib](references.bib) | Bibliography |
