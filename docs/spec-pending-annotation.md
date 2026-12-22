# Pending annotation

Holder and write: [design](design-pending-annotation.md). The holder keeps one annotation for the next write of an
[Edge](glossary/glossary-graph.md#edge) from a given source; the write inserts or reconciles one Edge. Neither reads a
Graph or Storage instance.

## Take of the held annotation

### Problem

A construction sets an annotation for a source and adds Edges in order. The first Edge written from that source must
receive the annotation, no other source's Edge may receive it, and it must reach one write only.

### Steps

State: `held`, an annotation with a source key, or none.

1. `start(s, a)`: set `held` to `(keyOf(s), a)`.
2. `clear()`: set `held` to none.
3. `take(s)`: when `held` is none, return null. When the key of `held` differs from `keyOf(s)`, return null and keep
   `held`. Otherwise set `held` to none and return its annotation.
4. `save()`: return `held`. `restore(x)`: set `held` to `x`.

### Invariants

- At most one annotation is held. Each `start` or `restore` permits at most one matching `take` before the next `start`, `restore` or `clear`.
- A `take` for a source with another key changes nothing.
- A `take` whose source has the key returns the annotation whether or not the caller then finds an Edge, so the
  annotation does not outlive the first write attempt from its source.
- `restore(save())` leaves the holder as it was, whatever `start`, `take` and `clear` calls came between.
- `keyOf` is called once per `start` and once per `take` that finds an annotation held.

### Termination

Each operation is straight-line code.

### Complexity

O(1) time and space per operation, and one key comparison per `take` while an annotation is held; a `take` while none
is held reads nothing.

## Write of one annotated Edge

### Problem

A source may write the same Edge more than once. The first write inserts it and puts the annotation on it; a later
write with an annotation must reconcile the annotation with the one the Edge carries, and a later write with none
must leave the Edge as it is.

### Steps

`writeAnnotatedEdge(existing, annotation, insert, stamp, combine)`:

1. When `existing` is null, let `edge = insert()`; when `annotation` is not null, call `stamp(edge, annotation)`.
2. Otherwise, when `annotation` is not null, call `combine(existing, annotation)`.
3. Otherwise do nothing.

### Invariants

- `insert` is called only when `existing` is null, and at most once.
- At most one of `stamp` and `combine` is called, and only with a non-null annotation.
- No lambda is called for an existing Edge written with no annotation.

### Termination

Straight-line code over three cases.

### Complexity

O(1) beyond the lambdas: one insertion, and one stamp or combine, at most. For the sequence `start(a, T)`,
`take(a)` = `T`, `write(null, T)` the Edge is inserted and stamped; a second `write(edge, null)` after `take(a)` =
null changes nothing; a `start(a, F)` before a third write combines `F` with the stamp `T`.
