# Stored Label Records

Declarations and types: [stored label records design](design-label-records.md). The history and the collapse log these records store: [counted label history](spec-label-history.md).

## Problem

A [`LabelHistory`](design-label-history.md) of one edge must survive in a storage row, and the labels it implies must stay in step with the label index of the graph. A caller that keeps the form in its own code repeats the encoding, the check of each record and the order of the writes. The caller supplies property names, markers and Edge tags.

## Entry Form (`LabelEntriesCodec`)

A row stores the labels of its history in `labels`. For a stored label `x` the property `key(x) = prefix + x.core` holds:

| History of `x` | Stored value |
|----------------|--------------|
| own, `first = 0` and `latest` is 0 or absent, not cut | absent |
| own, not cut | `[first, latest]`, with `latest` taken as `first` when absent |
| cut, not own | `[cut]` |
| cut and own | `[cut, first, latest]` |

### `decode(labels, property, origins)`

1. For each `x` in `labels`, read `v = property(key(x))`.
2. If `v` is null, record `x` as own with entry `(0, 0)`.
3. Otherwise read `v` as a list of checked parts. If its first part is `cut`, record `x` as cut and drop that part.
4. Two remaining parts give `(first, latest)` for an own `x`. Zero parts are valid only for a cut Label. An empty unmarked list raises `IllegalStateException` with `Malformed <diagnostic>: empty entry of x`. Other invalid counts raise `IllegalStateException` with `Malformed <diagnostic>: entry of x holds n parts`, where `n` includes the cut marker.
5. Return the history of the own entries and cuts, with `origins` unchanged.

`decodeRow(row)` reads `labels` from the row snapshot, then runs `decode` on the row's other snapshots. It reads no property that `labels` does not list.

### `owns(value)`

Absent is own. Otherwise the number of parts after an optional leading `cut` is 2 for an own label and 0 or 1 for the others; the result is whether it is 2.

### `encode(label, entries)` and `changes(before, entries, property, fresh)`

1. `encode` gives `[cut] + counts` for a cut label, null for an own label at `(0, 0)` and for a label that is not own and not cut, and `counts` for every other own label.
2. `changes` takes each label of `before` and of `entries.stored`. The new value is `encode` for a label still stored and null for one no longer stored.
3. A write is listed when the value differs from `property(key(label))`. A `fresh` row lists every still-stored label, so a value that shows through from another layer is replaced.
4. Null in the result deletes the property.

## Collapse Log Records (`CollapseLogCodec`)

Per label `x`: the header `header + x` holds `[count, arrivals]` or `[count, arrivals, parent]`; the link `link + k + "_" + x` holds the parent's count at collapse `k`; the arrival `arrival + c + "_" + i + "_" + x` holds `[child, j]`.

1. `decodeHeader` reads a list of two or three parts, with integer counts and a string parent; any other shape raises `IllegalStateException` with the text `Malformed <diagnostic>: ...`.
2. `decodeLink` reads one integer; `decodeArrival` reads a string and an integer.
3. `labelsOf(name, value)` chooses the kind by the key start, decodes `value` as that kind, and returns the labels the record retains: for a header, `x` and its parent; for a link, `x`; for an arrival, `x` and the child. A key of no kind gives an empty list.

The library reads and appends no record; the owner of a metadata store does.

## Implied Edge Labels (`ImpliedEdgeLabels`)

An Edge is eligible when `implies(edge.eTag)` is true. For ineligible Edges, `labels` and `indexedLabels` return `storedLabels`. `entries` still decodes history and `asMap` projects visible Labels when the `labels` field exists. Call writers only for eligible Edges.

### Readers

1. `entries(edge)`: `decode(edge.storedLabels, property of the composed row)`.
2. `labels(edge)`: the stored labels, or for an eligible edge `entries(edge).visible(log)` inside `storage.criticalSection`.
3. `indexedLabels(edge)`: the stored labels and, for an eligible edge with a row in the frozen layer, the labels that row lists.
4. `labelsIn(edge, layer)`: null without a row in `layer`; otherwise `decodeRow(row).visible(log)` for an eligible edge and `stored` for the others.
5. `ownsLabel(edge, label, layer)`: the row in `layer` lists `label` in `labels` and, for an eligible edge, `owns` holds for the entry of `label` in that layer.
6. `asMap(edge, replace)`: inside the critical section, read the composed row and its history. When the row contains `labels`, put the visible Labels under that key, skip each property that `labelOf` names, and put every other property as `replace(name, value, history)` or, when that is null, its snapshot.

### Writers

All run inside `storage.criticalSection` of the caller.

1. `writeEntries(edge, before, updated, property, fresh)`: compute `changes(before.stored, updated, property, fresh)`; if it is not empty, one `setEdgeProperties` call stores it. The labels property is left to the caller.
2. `write(edge, label)`: `updated = entries(edge).write(log, label)`; then `writeEntries`. The caller then calls `PosetTrait.addEdge`, which records `label` alone in the label index.
3. `writeActive(graph, edge, row, label)`: `before` is `decodeRow(row)`, or an empty history when `row` is null; `updated = before.write(log, label)`; `writeEntries` reads the old values from `row` and is `fresh` when `row` is null; then `graph.setLabels(edge, updated.stored)`.
4. `remove(graph, edge, label)`: if `label` is not in `entries.visible(log)`, change nothing. Else `left = entries.remove(log, label)`. When `left` is null, `graph.setLabels(edge, entries.stored)` runs first, so a revert that restores the edge finds its labels, and then `graph.delEdge(src, dst, tag)` removes the edge. Otherwise `writeEntries(edge, entries, left)` and `graph.setLabels(edge, left.stored)`.

## Complexity

- `decode`: one property read per stored label; `decodeRow` reads each of them from the row snapshot. `entries` and the default reads of `writeEntries` make the reads of one call through one reader of the edge: a storage with an interpretation view resolves the restored image, the property family and the tag of the edge once per call, and each label then costs one read of its own property, preceded by one `hasActiveEdgeProperty` read of the family anchor when the property has one.
- `changes` reads each distinct Label property in the union at most once, skipping the old value for a fresh stored Label.
- `write` leaves the Label update to the caller. `writeActive` calls `setLabels` once. `remove` skips invisible Labels and otherwise deletes or updates the Edge. Only nonempty property changes require a batch. See [counted label history](spec-label-history.md) for traversal costs.
- `labels` decodes only eligible Edges. `asMap` decodes the row and computes visibility only for an existing `labels` field.
