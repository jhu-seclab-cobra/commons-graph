# Merge Law Specifications

The [merge laws](model.md#merge-laws) govern four pure operations. Label merge, [Owner union](glossary/glossary-merge.md#owner-union) and [Property merge](glossary/glossary-merge.md#property-merge) take a base value and each writer's before-image and after-image. Edge coalescing takes additions and present Edges under the [Graph's unique keys](design-graph.md#graphmergelaws).

## Label Merge

### Problem

Given the base label set and the label changes of several writers, find the merged label set, or the label whose changes oppose. Correct when each writer's change is read against its own before-image and the result does not depend on writer order.

### Steps

1. For each writer, its additions are `after - before`; its removals are `before - after`.
2. Collect the union of all additions and the union of all removals.
3. If a label is in both unions, fail the whole set.
4. Return `(base + additions) - removals`.

### Invariants

- A label no writer changes keeps its base state, whatever the writers' before-images held.
- Two writers adding one label, or removing one label, give the same result as one writer.

### Termination

One finite pass over W writers and their finite label sets.

### Complexity

Expected O((W + 1) * (1 + L)) time and space for at most L labels per image, the base included, assuming constant-time label hashing and set operations.

## Owner Union

### Problem

Given the base owner set and the owner sets of several writers, find the merged owner set. Correct when every owner a writer added is present and the result is equal in either order.

### Steps

1. For each writer, its added owners are `after - before`.
2. If no writer added an owner, return the base unchanged; an absent base stays absent unless a writer's before-image lacks the key and its after-image holds it, and then the result is the empty owner set.
3. Otherwise return the base owners plus the union of the added owners.

### Invariants

- The result contains the base owners; no writer removes an owner.
- A union is commutative and idempotent, so the writer order and repeated writers do not change the result.

### Termination

One finite pass over W writers and their finite owner sets.

### Complexity

Expected O((W + 1) * (1 + S)) time and space for at most S owners per image, the base included, assuming constant-time owner hashing and set operations.

## Property Merge

### Problem

Given the base value of one property and the changes of several writers, find the merged value, or the opposing writes. A change is a writer whose after-image differs from its before-image; null is an absent key.

### Steps — default law

1. Keep the changing writers. If none, return the base.
2. If their after-images are not all equal, fail the whole set.
3. Let `v` be the common after-image. If the base equals `v`, or every changing writer's before-image equals the base, return `v`.
4. Otherwise the base moved away from a writer's before-image to another value: fail.

### Steps — immutable law

1. If the base is absent, apply the default law.
2. Otherwise if a changing writer's after-image differs from the base, fail; else return the base.

### Invariants

- Equal writes are idempotent. No result depends on writer order. A writer's stale before-image never overwrites a base value that differs from what it wrote.

### Termination

One finite pass over W writers.

### Complexity

Expected O(1 + W * C) time and O(W) auxiliary space for Value hash/equality cost C; a Value may contain an unbounded collection, so C is not assumed constant.

## Edge Coalescing

### Problem

Given prospective edge additions, already translated to final node IDs and tags, and the edges present, find the distinct edges to add or the shared declared key. Correct when edges with one `(src, dst, tag)` triple coalesce and no two distinct edges share the components of one declared unique key.

### Steps

1. Collect the additions into a set of triples.
2. Index the declared keys of the present edges: declaration name and components to the first edge holding them.
3. For each coalesced edge and each of its declared keys, look the key up. If another edge holds it, fail the whole set; else record the edge as holder.
4. Return the coalesced set.

### Invariants

- An addition equal to a present edge never conflicts with it.
- The result set does not depend on the order of the additions; a failure does not depend on it either.

### Termination

One finite pass over the present edges and one over the coalesced edges.

### Complexity

For P present edges, A additions and at most K declarations per edge (K >= 1), time is O((P + A) * K) and auxiliary space is O(A + (P + A) * K), assuming bounded key size and constant-time expected hash operations.
