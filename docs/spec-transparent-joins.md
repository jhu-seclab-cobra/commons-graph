# Transparent Members

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[transparent members design](design-transparent-joins.md). The functions operate on keys linked through a caller
function; they require no Graph or Storage instance.

## Member expansion

### Problem

Given a key and a function that lists the members of a key, return the members of the key with each transparent
member replaced by its own members. A transparent member stands in place of its own members. Replacement is one level
deep: the members of a transparent member are not tested and not read.

### Steps

1. Read the members of `of` once and take their keys in order.
2. Test each key once, in order. When no key is transparent, return the keys as they are.
3. At the first transparent key, start the result with the keys before it, as a set that keeps insertion order.
4. For each key from there on: when it is transparent, read its members once and add their keys; otherwise add the key.
5. Return the set as a list.

### Invariants

- `members` runs once for `of` and once for each transparent key of `of`; `transparent` runs once per key of `of`
  and never on a key that a transparent member contributed.
- After the first replacement each key appears once, at its first position, whichever member contributed it.
- A transparent key never remains in the result at the first level; one that a transparent member contributed does.
- With no transparent key the result is the list of keys of the first read, repeats and order unchanged.

### Termination

The keys of one read are finite and each is visited once, so the loop ends after at most one read per key.

### Complexity

Time O(M + T) for M members of `of` and T members summed over the transparent members read; space O(M + T) for the
set. For `n → [a, t, b]`, `t → [c, u, a]` with `t` and `u` transparent the result is `a, c, u, b`: `u` was a member of
a transparent member and is kept, and `a` appears once.

## Member edge

### Problem

Given a key, a member `source` and a function that lists the members of a key together with a payload, return the
identity and the payload of the edge to `source`: the direct edge first, otherwise the edge held by the first
transparent member that lists `source`.

### Steps

1. Read the members of `of` once. When one of them equals `source`, return the identity that `edgeId` builds from `of`
   and `source`, with that member's payload.
2. Otherwise take the members of `of` in order and skip each that is not transparent.
3. For a transparent member, read its members once. When one of them equals `source`, return the identity that
   `edgeId` builds from the transparent member and `source`, with that member's payload.
4. When no member gave an edge, return null.

### Invariants

- The direct edge wins over every edge through a transparent member, and no transparent member is tested or read when
  a direct edge exists.
- Among transparent members the earliest in the order of the first read wins; later ones are not read.
- A transparent member is read at most once per call.

### Termination

The members of `of` are finite and each is visited once.

### Complexity

Time O(M + T) for M members of `of` and T members summed over the transparent members read; no allocation beyond the
returned pair. For `n → [t, s]`, `t → [s]` the edge to `s` is the direct one, and `t` is not read; for `n → [t]`,
`t → [s]` it is the edge held by `t`.
