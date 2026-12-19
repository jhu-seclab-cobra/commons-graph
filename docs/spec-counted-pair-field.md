# Counted Pair Field Algorithm

Types and operations: [Counted pair field design](design-counted-pair-field.md). A stored list holds one entry per
pair; decoding checks each entry once and the enumeration reads each pair once.

## Decode a Stored List

### Problem

Given a stored list `L` in the layout of `StoredTrees`, produce the map `M` from each pair to its count, oldest entry
first, or fail.

### Precondition

`L` is a list value. Its entries are not changed in place during the call.

### Steps

1. Let `F` be the entries of `StoredTrees.decode(L)`, each captured as a list of parts, in oldest-first order.
2. For each `f` in `F`:
   a. Fail unless `f` has two or three parts.
   b. Let `p = pairOf(text(f[0]), text(f[1]))`; fail when a part is not text.
   c. Let `c = int(f[2])` when `f` has three parts, otherwise 0; fail when `f[2]` is not an integer in
      `0..Int.MAX_VALUE`.
   d. Fail when `M` holds `p`; otherwise set `M[p] = c`.

### Invariants

- Each entry is captured once and builds one pair.
- `M` holds each pair once, in the order of its entry, and no entry is skipped.
- A failure raises before `M` is returned.

### Termination

`F` is finite and each step visits one entry.

### Complexity

O(n) pair constructions and map insertions for n entries, with no pass beyond the tree check of `StoredTrees`.

### Edge cases

- An empty list gives an empty map.
- An entry of two parts and an entry of three parts with count 0 give the same count 0 and the same pair, so the
  second of two such entries fails as a repeated pair.

## Prepend and Enumerate

### Problem

Add one entry to a list without copying it, and list the references of a sequence of pairs.

### Steps

1. `prepend(L, p, c)` calls `StoredTrees.encode(L, p)` once; its entry is `[first(p), second(p)]` when `c == 0` and
   `[first(p), second(p), c]` otherwise.
2. `encode(M)` prepends the entries of `M` in map order, so the first entry is the oldest.
3. `references(P, node, label)` visits each `p` of `P` in order: it adds `node(second(p))`, then adds
   `label(first(p))` when that is not null.

### Invariants

- The entry is built once per `prepend`, and shares every list older than the leading trees.
- The reference order is the pair order, and within one pair the second text precedes the first.

### Complexity

`prepend` reads at most six old list elements and is O(1). `references` is O(n) with two projections per pair.

### Edge cases

- A null `label` result adds nothing for that pair.
- A caller that passes the pairs of a persistent tree and the pairs of a decoded list in the same order gets the same
  references.
