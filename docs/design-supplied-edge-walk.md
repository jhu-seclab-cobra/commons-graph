# Supplied Edge Walk Design

Algorithm: [Supplied edge walk specification](spec-supplied-edge-walk.md). Supplied reads: [Storage design](design-storage.md). Observation helper: [Buffer scope design](design-storage-buffer-scope.md). Direction enum: [Adjacency reads design](design-adjacency-reads.md).

## Design Overview

- **Functions:** Public inline `SuppliedEdgeReads.walkSuppliedEdges` in `SuppliedEdgeWalk.kt` (`edu.jhu.cobra.commons.graph.storage`).
- **Relationships:** Calls `getSuppliedOutgoingEdges` or `getSuppliedIncomingEdges` according to `EdgeDirection`, then lazily reads `getSuppliedEdgeStructure` and `getSuppliedEdgeContents` on `SuppliedEdgeReads`, passing the contents through `Supplied.observed` (`SuppliedObservation.kt`).
- **Abstract:** Endpoint type `E` and record type `R` are caller type parameters; tag selection (`acceptTag`), endpoint resolution (`resolveEndpoint`), record construction (`build`), and supplier observation (`observe`) are caller parameters.
- **Exceptions:** None of its own. Propagates any exception thrown by `SuppliedEdgeReads` (such as `EntityNotExistException` when a non-null `nodeRow` is absent) or by caller lambdas.
- **Dependency roles:** Helper extension on `SuppliedEdgeReads` for callers that filter supplied adjacency by tag and defer edge-content reads. It carries no graph wrapper, domain edge tag, or application record type.

## Function Specifications

### `SuppliedEdgeReads.walkSuppliedEdges(nodeRow, direction, observe, acceptTag, resolveEndpoint, build)`

- **Visibility:** Public inline extension function on `SuppliedEdgeReads`.
- **Responsibility:** Walk the supplied incident edge IDs of `nodeRow` in `direction` as a lazy sequence, keeping each edge whose tag `acceptTag` accepts and whose both endpoints `resolveEndpoint` resolves, reporting its structure's suppliers to `observe` before calling `build`, and supplying a zero-argument `contents` callback that reads `getSuppliedEdgeContents` and reports its suppliers to `observe` only when invoked.
- **Inputs:**
  - `nodeRow: Int?` — storage row of the node, or null when the caller holds no row for it.
  - `direction: EdgeDirection` — `OUTGOING` or `INCOMING`.
  - `observe: (Set<WriteBuffer>) -> Unit` — observer receiving structure suppliers of kept edges and contents suppliers on demand.
  - `acceptTag: (String) -> Boolean` — tag filter applied to each edge structure before endpoint resolution.
  - `resolveEndpoint: (Int) -> E?` — maps a logical node row ID to `E`, or null to drop the edge before reporting.
  - `build: (src: E, dst: E, tag: String, contents: () -> ContentMap) -> R` — builds one caller record per kept edge.
- **Order and buffer-state guarantee:** Rejected tags and edges with an unresolved source or destination call `observe` zero times. For each kept edge, `observe(structure.suppliers)` runs only after `acceptTag` and both endpoint resolutions succeed. Edge contents are not read and their suppliers are not reported until the caller invokes `contents()`. Opens, commits, holds, publishes, and discards no buffer.
- **Cost:** One supplied adjacency read when `nodeRow` is non-null; lazily one `getSuppliedEdgeStructure` read and one `acceptTag` call per pulled edge ID; `resolveEndpoint` at most twice per tag-accepted edge; one `observe` call per kept edge; one `getSuppliedEdgeContents` read and `observe` call per invoked `contents()` callback. Allocates no intermediate collection beyond the storage's adjacency set and the lazy sequence wrapper.

Code: `storage/SuppliedEdgeWalk.kt`

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.EdgeDirection
import edu.jhu.cobra.commons.graph.storage.SuppliedEdgeReads
import edu.jhu.cobra.commons.graph.storage.walkSuppliedEdges

val records = reads.walkSuppliedEdges(
    nodeRow = row,
    direction = EdgeDirection.OUTGOING,
    observe = observer,
    acceptTag = { it == expectedTag },
    resolveEndpoint = ::resolveId,
) { src, dst, tag, contents ->
    EdgeSummary(src, dst, tag, contents)
}
```
