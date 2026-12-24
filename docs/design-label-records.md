# Stored Label Records Design

## Design Overview

- **Types:** `LabelEntriesCodec<O>`, `CollapseLogCodec` (with its nested `Header`), `ImpliedEdgeLabels<O>`.
- **Relationships:** `LabelEntriesCodec` turns the per-label properties of one edge row into a [`LabelHistory`](design-label-history.md) and back. `CollapseLogCodec` names and decodes the metadata records of a collapse log. `ImpliedEdgeLabels` reads the labels of an edge through a codec and a `LabelCollapseLog`, and writes one label to an edge under the storage's critical section, then publishes the stored set to the label index of the graph.
- **Abstract:** None. `LabelEntriesCodec` and `CollapseLogCodec` are open, so a caller declares its property names once by extending the class.
- **Exceptions:** `IllegalStateException` from a decode of a malformed record, with the text `Malformed <diagnostic>: ...`; `IllegalArgumentException` from `ImpliedEdgeLabels.write` and `writeActive` on a cut label.
- **Dependency roles:** The codecs read and write only values; they hold no storage. `ImpliedEdgeLabels` holds a `ContentStorage`, a codec and a `LabelCollapseLog`, and calls `PosetTrait.setLabels` and `PosetTrait.delEdge` of the graph its caller passes.

The declarations live in `edu.jhu.cobra.commons.graph.poset`. Names of properties, the cut marker and the record keys belong to the caller; the library fixes only the shape of each record. Steps and bounds: [Stored label records](spec-label-records.md).

## Class / Type Specifications

### `LabelEntriesCodec<O>(prefix, cut, diagnostic)`

Code: `poset/LabelEntriesCodec.kt`

- **Visibility:** Public open class.
- **Responsibility:** Define the stored form of the entries of one edge row: one property per stored label, named `prefix` followed by the label's core. The `labels` property of the row keeps the stored labels. An own label first written at count 0 and never written since has no property.
- **Members:**

| Member | Behavior | Errors |
|--------|----------|--------|
| `key(label)` | Name of the property of `label` | -- |
| `labelOf(name)` | The label a property name belongs to; null for another property | -- |
| `decode(labels, property, origins)` | History of the stored `labels`, reading each label through `property`; `origins` enter the history unchanged | `IllegalStateException` on a malformed entry |
| `decodeRow(row)` | History of a row, reading only `labels` and the entries it lists | as `decode` |
| `owns(value)` | Whether an entry value is that of an own label | `IllegalStateException` on a non-list |
| `encode(label, entries)` | Property value of `label`; null when the property is absent | -- |
| `changes(before, entries, property, fresh)` | The property writes that turn the row into `entries`; null deletes | -- |

- **Stored forms:** absent: own at count 0; `[first, latest]`: own; `[cut]`: cut and not own; `[cut, first, latest]`: own and cut. `cut` is the marker the constructor gives.
- **Origins:** the `origins` of a history are not stored; the caller keeps them in its own record.

### `CollapseLogCodec(header, link, arrival, diagnostic)`

Code: `poset/CollapseLogCodec.kt`

- **Visibility:** Public open class.
- **Responsibility:** Define the metadata records that persist a collapse log, per label `x`: the header `[count, arrivals, parent?]` under `header + x`; the link, the parent's count at collapse `k`, under `link + k + "_" + x`; the arrival `[child, j]` under `arrival + count + "_" + i + "_" + x`.
- **Members:** `headerKey`, `linkKey`, `arrivalKey`, `decodeHeader`, `decodeLink`, `decodeArrival`, and `labelsOf(name, value)`, the labels a record of any of the three kinds retains. The nested `Header(count, arrivals, parent)` has `value()`, the stored list.
- **Not included:** reading and appending records in a storage, which is the caller's (a log decides where its metadata lives).

### `ImpliedEdgeLabels<O>(storage, codec, log, implies)`

Code: `poset/ImpliedEdgeLabels.kt`

- **Visibility:** Public final class.
- **Responsibility:** For edges whose tag `implies` accepts, give the stored, visible, indexed and per-layer labels, ownership, the map form, and the write and removal of one label. Every other edge keeps only its stored labels; its graph leaves it to `PosetTrait`.
- **Readers:** `entries(edge)`; `labels(edge)`; `indexedLabels(edge)`, the stored labels plus the labels of the edge's row in the frozen layer; `labelsIn(edge, layer)`; `ownsLabel(edge, label, layer)`; inline `asMap(edge, replace)`, the row without the per-label properties and with `labels` listing the visible labels. `replace` gives the value that stands for another property, or null to keep its snapshot.
- **Writers:** `writeEntries(edge, before, updated, property, fresh)`, one `setEdgeProperties` batch; `write(edge, label)`; `writeActive(graph, edge, row, label)`, for the first write after a freeze; `remove(graph, edge, label)`.
- **Locking:** the caller wraps each writer in `storage.criticalSection`; `labels` and `asMap` take the section themselves.

## Exception / Error Types

| Exception | When raised |
|-----------|-------------|
| `IllegalStateException` | a stored entry or collapse record is not a list of the expected parts or holds a non-integer count |
| `IllegalArgumentException` | `write` or `writeActive` of a label that is cut on the edge |

The four operations `writeEntries`, `write`, `writeActive` and `remove` require [GraphWrite](design-graph.md#graphwrite) even on a separately constructed instance. Reads are unrestricted.

## Caller Example

```kotlin
object Entries : LabelEntriesCodec<Origin>(prefix = "e_", cut = "cut", diagnostic = "entries")

class Facts(storage: ContentStorage, log: LabelCollapseLog) {
    val implied = ImpliedEdgeLabels(storage, Entries, log) { tag -> tag == "refer" }
}

// In the graph's edge type: labels = implied.labels(this); indexedLabels = implied.indexedLabels(this).
// Within the labeled addEdge override, before super.addEdge
implied.write(edge, label)
```
