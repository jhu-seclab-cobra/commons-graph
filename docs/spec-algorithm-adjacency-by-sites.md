# Adjacency by sites

Input and output types: [adjacency by sites design](design-algorithm-adjacency-by-sites.md). The function projects a
two-step vertex-to-site-to-target relation to an adjacency map; it requires no Graph or Storage instance.

## Two-step projection to adjacency

### Problem

Given a finite sequence `vertices`, a key extractor `idOf: (V) -> K`, a site query `sites: (V) -> Sequence<S>`, a
target query `targets: (S) -> Sequence<K>` and a cancellation check `cancel: () -> Unit`, build an adjacency map from
each vertex key to the distinct target keys reachable through its sites.

### Steps

1. Allocate an empty insertion-ordered map `graph`.
2. For each `vertex` in `vertices` in encounter order:
   1. Call `cancel()`.
   2. Compute `key = idOf(vertex)`.
   3. Call `sites(vertex)` once and lazily flatten each yielded `site` through `targets(site)`, inserting each target
      key into an insertion-ordered set of distinct keys.
   4. Store that set in `graph` under `key`.
3. Return `graph`.

### Invariants

- Each distinct key retains the targets of its last vertex at the position of its first occurrence. A last vertex with no targets contributes an empty set.
- `cancel` is invoked once per vertex before `sites` is called for that vertex.
- `sites` is called once per vertex and `targets` is called once per yielded site, both in encounter order; neither
  sequence is materialized into an intermediate list.
- Target keys of a vertex appear in their first-seen order without duplicates; a target key absent from `vertices` stays
  in the target set and receives no key in `graph`.
- If `idOf` produces a key already in `graph`, the later entry replaces the earlier set at the first key position.
- An exception thrown by `cancel`, `idOf`, `sites` or `targets` aborts the projection and reaches the caller without
  exposing a partial map.

### Termination

Each finite vertex, site and target sequence is consumed once in a single pass with no recursion or back-edges.

### Complexity

For `V` vertices, `S` yielded sites and `D` yielded target occurrences, the projection executes `V` calls to `cancel`,
`idOf` and `sites`, `S` calls to `targets`, and `O(V + S + D)` expected time with constant-time hashing. The map has one entry per distinct key. Peak space includes sets later replaced and the new set being built, O(V + D) overall.
