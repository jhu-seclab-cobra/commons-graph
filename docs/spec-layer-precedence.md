# Layer precedence

Declarations: [layer precedence design](design-layer-precedence.md). The functions work on [labels](glossary/glossary-labels.md#label) and require no Graph or Storage instance.

## Finding the keys a region covers

### Problem

A traversal keeps regions open, each under a header and a label with the members it covers. For a read under a label, find whether a key has all its members inside one region that the read can see. Start rule: no region is open.

### Steps

1. When no region is open, return no test.
2. Visit the open regions. A region under the read label is visible. A region under another label is visible when that label is an ancestor of the read label; the first such region reads the ancestors of the read label once, and the later ones reuse them.
3. When no region is visible, return no test.
4. Return the test: for a key, read its members; the key is covered when it has a member and one visible region holds every member.

### Invariants

- The ancestors of the read label are read at most once per query, and not when every open region is under the read label.
- A key with no member is never covered.
- The test keeps the regions visible when it was built; a later `open` or `close` does not change it.

### Termination

One pass over the open regions; the test makes one pass over the visible regions and the members of its key.

### Complexity

Time O(R + A) for R open regions and A ancestors of the read label, then O(V × M) per key for V visible regions and M members; space O(V) for the test.

## Keeping the nearest context of each declaration

### Problem

Labels carry a rank, and each label has a context that belongs to a declaration. Keep the labels of the nearest context of each declaration, and find the rank at which an owner's declaration first occurs. Start rule: the rank map lists the labels in the order the read inherits them.

### Steps

1. For each label in the order of the rank map, take its context and the declaration of that context.
2. Keep the label when the context has no declaration. Otherwise record the context for its declaration when none is recorded, and keep the label only when the recorded context is its context.
3. For the boundary, return `Int.MAX_VALUE` when there is no declaration function. Otherwise ask the owner once; with no owner return `Int.MAX_VALUE`.
4. Return the position of the first label of the ordered list whose declaration is the owner's, else `Int.MAX_VALUE`.

### Invariants

- Each declaration keeps exactly one context, the one of its first label in rank-map order, and a label of another context of that declaration is dropped.
- The owner is asked at most once and never when there is no declaration function.

### Termination

One pass over the rank map and one over the ordered list.

### Complexity

Time O(L) for L labels, space O(D) for D declarations plus the result map.

## Choosing the edges of a key by layer

### Problem

The edges of one key hold labels in an active layer and a frozen layer. Given the labels to try, nearest first, choose the edges of the first label that selects any: the active layer wins, and the frozen layer counts only where the active layer wrote nothing. Start rule: every edge is a candidate.

### Steps

1. Without an edge, return no selection.
2. Read the active labels of each edge once.
3. For each label in order, take the edges whose active labels hold it. When there are any, return them in the active layer.
4. Otherwise, take the context of the label. When it is the context of an active label of any edge, go on to the next label; the contexts of the active labels are read once, at the first label that reaches this step.
5. Otherwise read the frozen labels of each edge, once at the first label that reaches this step, and take the edges whose frozen labels hold the label. When there are any, return them in the frozen layer.
6. After the last label, return no selection.

### Invariants

- The first label that selects ends the walk, and for that label the active edges are chosen before the frozen edges.
- A frozen label of a context that an active label wrote is never chosen.
- The frozen layer is not read when a label selects in the active layer first, and each layer is read at most once per edge.
- The chosen edges keep the order of `edges`; the layer is that of the labels that selected them.

### Termination

One pass over the labels; each step reads the edges once.

### Complexity

Time O(L × E) for L labels and E edges, plus one `active`, one `frozen` and one `contextOf` call per label of an edge; space O(E) for the labels of each layer and O(C) for the written contexts.
