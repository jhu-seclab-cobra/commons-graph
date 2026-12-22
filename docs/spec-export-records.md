# Export Records Algorithm

Types: [Export records design](design-export-records.md).

## Edge Records

### Problem

Given a Storage and wrappers of its Graph Edges, build one record per Edge row between Graph rows and order the records totally. Correct when every Graph Edge appears once, no parent link of a Label appears, the record keys and the order are the same for equal inputs, and a malformed Storage fails.

### Precondition

Each wrapper is bound to a row of `storage`. The wrappers come from the Graph views that share `storage`.

### Steps

1. Put each wrapper in a map by its storage ID. When an ID is already present, throw `IllegalStateException` with `Storage edge <id> has multiple graph wrappers`.
2. For each Edge ID of `storage` in storage order, classify the row with `getEdgeRowKind`; skip a row of kind `OTHER`.
3. For each remaining row, take its wrapper from the map, or throw `IllegalStateException` with `Storage edge <id> has no typed graph wrapper`. Build the record `from`, `to`, `type`, `label`, `props` from the wrapper and keep the wrapper's Edge tag beside it.
4. Sort the pairs by source Node ID, destination Node ID, type name, the label texts joined by a comma, and Edge tag, each in ascending text order. Return the records in that order.

### Invariants

- The result holds one record per Edge row of kind `GRAPH_EDGE`.
- The sort is stable: two records equal in all five keys keep the order of `storage.edgeIDs`.
- The label list of a record is sorted; `props` iterates in key order.

### Termination

Each step is a bounded pass over the Edge rows or the wrappers.

### Complexity

Time O(E log E) comparisons for E Edge rows, each comparison reading its record keys; one pass for the map and one for the classification. Space O(E) for the map and the records, with no further copy.

### Edge cases

- Every wrapper contributes its storage ID to the duplicate check. Only Graph Edge rows require record fields.
- With no Graph Edge, the result is empty.
- An Edge row that joins a Graph row and a Label row fails in step 2 with `IllegalStateException`.

## Label Order Records

### Problem

Given a Label hierarchy, build one record per named parent link and order them totally. Correct when each link of each Label of `allLabels` appears once.

### Steps

1. For each Label of `poset.allLabels`, read `getParents(label)`.
2. For each pair `(name, parent)`, build the record `label`, `parent`, `name` from the texts of the two Labels and the name.
3. Sort the records by label text, parent text and name; return them.

### Invariants

- The records are ordered by the three keys; two links of one Label differ in name, so no two records are equal.

### Complexity

Count one parent read per Label even with no links, plus O(L log(L + 1)) comparisons for L links.

### Edge cases

- A Label without parents, such as a structural bound, gives no record.

## Sorted Properties

### Problem

Given a property map and a set of promoted keys, give the other entries in key order with each value as a JSON tree.

### Steps

1. Drop each entry whose key is in the promoted set.
2. Sort the remaining entries by key in ascending text order.
3. Project each value with `toJsonTree` and collect the pairs in a map that keeps the order.

### Complexity

O(P log P) for P entries plus one projection per remaining value.

### Edge cases

- An empty promoted set drops nothing; a promoted key absent from the map is ignored.
- A value nested beyond the supported depth fails in `toJsonTree`.

## Surrogate Escape

### Problem

Given a JSON text, write each unpaired surrogate unit as an escape, so that an encoder that rejects such a unit accepts the text and a JSON reader recovers the unit. Correct when a surrogate pair is not changed and every other surrogate unit is replaced.

### Steps

1. Scan from the start: when the unit at the index is a high unit followed by a low unit, skip both; when it is any other surrogate unit, it is a hit; otherwise skip it.
2. When the scan finds no hit, return the text.
3. Otherwise, for each hit, copy the run of units before it and append `\u` and the lowercase hexadecimal of the unit, which has four digits. Continue the scan after the hit. Copy the rest and return the result.

### Invariants

- The result holds the escape of each unpaired unit and each other unit as it was.
- The scan reads each unit once.

### Complexity

Time O(n) for n units; space O(1) when there is no hit, otherwise one builder of the length plus five for the first hit.

### Edge cases

- A low unit followed by a high unit is two hits.
- A high unit at the end of the text is a hit.
