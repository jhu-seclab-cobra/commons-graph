# Captured History Algorithm

Types and operations: [Captured history design](design-captured-history.md). A persistent history is replayed oldest
first with a check for a repeated pair, and two single-label histories are compared by their entries in order.

## Replay by Label

### Problem

Given a persistent history `H` of pairs `(l, i)`, newest first, produce the map `G` from label to the list of inputs of
that label in recording order, and fail when a pair occurs twice.

### Precondition

`H` is null or a well-formed `StoredTreeLink`. Labels and inputs compare by `equals` and `hashCode`, which stay
unchanged while `replayByLabel` runs.

### Steps

State: an empty ordered map `G` and an empty set `S`.

1. List the pairs of `H` newest first and visit them in reverse, so the oldest pair comes first.
2. For each pair `(l, i)`:
   a. If `(l, i)` is in `S`, fail with `IllegalStateException(repeated(l, i))`.
   b. Add `(l, i)` to `S`.
   c. Append `i` to the list `G[l]`, creating it at the first occurrence of `l`.
3. Return `G`.

### Invariants

- After each pair, `G` holds the inputs of the pairs visited so far, grouped by label, and `S` holds exactly those
  pairs.
- The keys of `G` are ordered by the oldest pair of each label, and each list is ordered by recording.

### Termination

The loop visits each pair of `H` once and `H` is finite.

### Complexity

With `n` pairs and constant expected hash cost the replay is O(n) time. It allocates one list of `n` pairs for the
traversal, `S` and `G`, so its space is O(n). `repeated` runs at most once.

### Edge cases

- A null `H` returns an empty map.
- The same input under two labels is two distinct pairs and is accepted; the same label with two equal inputs is
  rejected at the second occurrence in recording order.

## Single-Label History Order and Equality

### Problem

Order the entries of a history and compare two histories so that equal entries in equal order under an equal label give
equal histories, however their trees are shaped.

### Steps

1. `entries()`: list the entries of the trees newest first, reverse the list and return it as an unmodifiable list.
2. `newest`: return the entry at the root of the first tree.
3. `equals(other)`: true for the same object; otherwise true when `other` is a `SingleLabelHistory`, its label equals
   this label and `entries()` of both are equal lists.
4. `hashCode()`: `31 * label.hashCode() + entries().hashCode()`.

### Invariants

- `equals` is reflexive, symmetric and transitive when the labels and entries compare so.
- Equal histories have equal `hashCode`; the tree shape and the sharing of trees change neither.

### Complexity

`newest` is O(1). `entries()`, `equals` and `hashCode` are O(n) in the number of entries, with one list of `n` entries
allocated per call; a caller that compares often keeps a cheaper identity check in front, as `equals` does for the same
object.
