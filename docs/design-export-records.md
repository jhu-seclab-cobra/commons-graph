# Export Records Design

Algorithm: [Export records](spec-export-records.md). Graph rows: [Graph design](design-graph.md). Label hierarchy: [Label design](design-label.md).

## Design Overview

- **Classes**: none; four public top-level functions in the package `edu.jhu.cobra.commons.graph.export`, in `ExportRecords.kt` and `SurrogateEscape.kt`
- **Relationships**: `edgeRecords` reads a Storage through `getEdgeRowKind` and the wrappers of the caller; `labelOrderRecords` reads an `IPoset`; `toSortedJsonProperties` projects each value with `toJsonTree` of commons-value; `escapeUnpairedSurrogates` reads a text and uses `hasSurrogatePairAt` of commons-value
- **Abstract**: none
- **Exceptions**: `IllegalStateException` from `edgeRecords` and from the row classification it calls; no type of its own
- **Dependency roles**: Helpers without state. The caller owns which Graph views supply the edge wrappers, the header and node records of its export, the file format and the JSON writer.

A caller that writes a stored Graph as lines of JSON needs the same records for the same Storage every time. The package builds the edge records, the Label hierarchy records and the property maps as plain maps and lists, and fixes their order. It has no JSON dependency and knows no language name: the caller serializes the records with its own JSON writer and passes the text through `escapeUnpairedSurrogates` when its output encoding rejects an unpaired surrogate unit.

The package is named `export` because it prepares what an exporter writes; it is separate from `storage.nio`, whose exporter writes the native CSV format of a Storage.

## Function Specifications

Code: `export/ExportRecords.kt`

| Function | Behavior | Input | Output | Errors |
|----------|----------|-------|--------|--------|
| `edgeRecords` | One record per Edge row between Graph rows, in a total order. | `storage: IStorage`, `graphEdges: Sequence<AbcEdge>` | `List<Map<String, Any?>>` | `IllegalStateException` |
| `labelOrderRecords` | One record per named parent link of each Label, in a total order. | `poset: IPoset` | `List<Map<String, Any?>>` | none of its own |
| `toSortedJsonProperties` | Drops the promoted keys, orders the rest by key and projects each value as a JSON tree. | receiver `Map<String, IValue>`, `promoted: Set<String>` | `Map<String, Any?>` in key order | `IllegalArgumentException` for a value nested too deep |
| `escapeUnpairedSurrogates` | Writes each unpaired surrogate unit of a JSON text as `\uXXXX`. | receiver `String` | `String` | none |

### Edge records

Each record is a map with the keys `from`, `to`, `type`, `label` and `props`, in that order: the source and destination Node IDs, the type name of the wrapper, the label texts of the wrapper sorted ascending, and the `props` of the wrapper through `toSortedJsonProperties` with no promoted key. The records are ordered by source Node ID, destination Node ID, type name, the label texts joined by a comma and the Edge tag. The tag is the last sort key and is no record key.

`graphEdges` holds one wrapper for each Edge row of kind `GRAPH_EDGE`. A second wrapper of one Storage Edge fails with `Storage edge <id> has multiple graph wrappers`; a Graph Edge without a wrapper fails with `Storage edge <id> has no typed graph wrapper`. A row of kind `OTHER`, a parent link between two Label rows, needs no wrapper and gives no record. An Edge row that joins a Graph row and a Label row fails in `getEdgeRowKind`.

### Label order records

Each record is a map with the keys `label`, `parent` and `name`, in that order, for one named parent link of one Label of `IPoset.allLabels`. The records are ordered by label text, parent text and link name.

### Sorted properties

The result iterates in key order and holds the values of `IValue.toJsonTree`: `null`, `String`, `Long`, `Double`, `Boolean`, `List` and `Map`.

### Surrogate escape

Code: `export/SurrogateEscape.kt`

The escape applies to a JSON text, where a surrogate unit occurs only inside a string. A high unit followed by a low unit is a pair and stays raw; every other surrogate unit becomes `\u` and four lowercase hexadecimal digits, so a JSON reader reads back the same unit. A text without an unpaired unit is returned as the same instance.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.export.edgeRecords
import edu.jhu.cobra.commons.graph.export.escapeUnpairedSurrogates
import edu.jhu.cobra.commons.graph.export.labelOrderRecords
import edu.jhu.cobra.commons.graph.export.toSortedJsonProperties

val edges = edgeRecords(storage, graph.getAllEdges())
val labels = labelOrderRecords(poset)
val props = node.asMap().toSortedJsonProperties(promoted = setOf("id", "type"))
val line = writeJson(edges.first()).escapeUnpairedSurrogates()
```

## Open Gaps

- None.
