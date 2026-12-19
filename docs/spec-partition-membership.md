# Partition membership

Declarations and types: [partition membership design](design-partition-membership.md). The functions work on keys and `NodeID`s; they require no Graph or Storage instance.

## Reached partitions

### Problem

A request holds a set of reached partitions, which is a restricted finite set of keys or every partition, and a set of looked-up elements. Given an element and the keys of its partitions, decide whether the request holds the element. The state changes by two operations: a visit of a partition and a lookup of an element. A restricted request that visits a partition outside its set reaches every partition, because code outside the expected partitions may reach any element.

### Steps

1. Start with the reached set equal to the initial keys, null for every partition, and with no looked-up element.
2. To visit the partition `key`: if the reached set is null or contains `key`, stop; otherwise set the reached set to null.
3. To look up `element`: add it to the looked-up set.
4. To decide `holds(element, keys)`: read the reached set once. If it is null, return true. Return true if `element` is in the looked-up set. Return true if some key of `keys` is in the reached set or equals the global key. Otherwise return false.

### Invariants

- The reached set is either the initial keys or null; it is never changed in place, so a reader sees one whole set.
- The reached set changes at most once, from restricted to null; a null set stays null.
- The looked-up set only grows.
- An element held at one time is held later: the reached set only grows to every partition and the looked-up set only grows.

### Termination

Each operation consists of a constant number of steps, plus one scan over `keys` in `holds`.

### Complexity

A visit and a lookup cost expected O(1) time and one update of shared state, with constant-time key hashing and equality. `holds` costs expected O(k) for k keys of the element and no update. The state occupies O(r + l) space for r initial keys and l looked-up elements. A visit and a lookup are safe to run beside each other: a visit outside the set and a visit inside it give the same later answers whichever runs first, since the change to every partition is never undone.

## Ordering the held entries

### Problem

Given a sequence of entries, a function giving the keys of an entry or null, an eligibility test of an entry with its keys, and a function giving the sort text of an entry, return the entries without keys in their own order, followed by the eligible entries with keys in the text order of their sort texts. An entry with keys that is not eligible does not appear.

### Steps

1. Start with an empty unrecorded list and an empty recorded list.
2. For each entry in its own order, ask for its keys once. If they are null, append the entry to the unrecorded list. Otherwise check the eligibility of the entry with its keys once and, when true, append the entry to the recorded list.
3. If the recorded list is empty, return the unrecorded list.
4. Compute the sort text of each recorded entry once, order the recorded entries by it in `String` order, keeping the entry order among equal texts, and return the unrecorded list followed by the ordered recorded list.

### Invariants

- Every entry is asked for its keys exactly once, checked at most once and given a sort text at most once.
- The result holds each unrecorded entry and each eligible recorded entry once, and no other entry.
- The relative order of the unrecorded entries is their input order.

### Termination

Step 2 consumes the finite input once; steps 3 and 4 process the finite recorded list.

### Complexity

O(n) calls of each caller function for n entries and O(m log m) comparisons for m eligible recorded entries; sort texts are compared, not recomputed. The lists hold O(n) entries and m sort texts. For the entries `n1` without keys, `n3` and `n2` with eligible keys, the result is `n1, n2, n3`.
