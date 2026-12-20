# Position Index

Declaration: [Position index design](design-position-index.md). The operations touch no Graph or Storage instance; they call the supplied lambdas.

## Grouped Read and Cached Selection

### Problem

For a node and a position, give the selection of the outgoing edges of the node that hold that position, reading the outgoing edges of each node once and computing each selection once.

### Steps

`at(node, position, within)`:

1. Let `key = (node, position)`. If `selected` holds `key`, return it; `within` is not called.
2. Otherwise compute inside `within` and store the result under `key`:
   1. If `groups` holds no entry for `node`, read `outgoing(node)` once and store `groupBy(positionOf)` under `node`: each edge appears in the group of its position, in the order the read gave it.
   2. Return `select(position, group)`, where `group` is the stored list for `position`, or an empty list when none exists.

### Invariants

- `outgoing` is called at most once per node, and `positionOf` once per edge of that read.
- `select` is called at most once per node and position and gets only the edges of that position.
- A cached result is returned by identity, so a caller may keep it.
- A call that throws stores nothing for its `key`; a read that completed before the throw stays stored for its node.

### Termination

One pass over the edges of a node on its first lookup; every other step is a map probe and a lambda call.

### Complexity

- First lookup of a node: one `outgoing` call, one `positionOf` call and one map put per edge, plus the selection.
- Later lookup of another position of the node: no read, one probe of each map, plus the selection.
- Repeated lookup: one probe of `selected`, one `Pair` for the key.
- Space: one list per position of each node read, and one selection per node and position looked up.

## Layer of a Selected Label

### Problem

For the labels of one edge, give each label with the layer that holds it, preferring the active layer.

### Steps

`labelsByLayer(labels, labelsIn, emit)`:

1. Let `active = labelsIn(ACTIVE)` and `frozen = labelsIn(FROZEN)`, each as an empty set when null.
2. For each `label` of `labels` in order: when `label in active`, give `emit(label, ACTIVE)`; else when `label in frozen`, give `emit(label, FROZEN)`; else give nothing.

### Invariants

- A label in both layers gives one result, in the active layer.
- The results keep the order of `labels`; a label in neither layer is omitted.

### Complexity

Two `labelsIn` calls per edge and at most two set probes per label; one result list.
