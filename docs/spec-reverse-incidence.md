# Reverse incidence index

Types and operations: [design](design-reverse-incidence.md). The index keeps, per dependent, the set of dependencies its
last record read, and per dependency, the dependents that hold it.

## Record, drop and mark

### Problem

Keep two maps in step: `reads` (dependent to its dependency set) and `holders` (dependency to the set of dependents
whose `reads` entry contains it). After each operation, `holders[k]` contains `d` exactly when `reads[d]` contains `k`,
and no `holders` entry is empty. A change to a dependency marks its holders; a caller takes the marks it selects.

### Steps

1. `drop(d)`: remove `d` from the marks. Remove the entry `reads[d]`; for each dependency `k` of that entry, remove `d`
   from `holders[k]`, count one removal, and delete `holders[k]` when it becomes empty.
2. `record(d, set)`: run `drop(d)`. When `set` is not empty, store `reads[d] = set`; for each `k` in `set`, add `d` to
   `holders[k]` (creating it when absent); count `set.size` insertions.
3. `mark(k)`: for each `d` in `holders[k]`, count one visit and append `d` to the marks unless it is present.
4. `markDependent(d)`: append `d` to the marks when `reads` has an entry for `d` and the marks lack it.
5. `take(selected)`: collect the marks in marking order for which `selected` is true, remove them from the marks and
   return them.

### Invariants

- `holders[k]` contains `d` exactly when `reads[d]` contains `k`; no `holders` entry and no `reads` entry is empty.
- A marked dependent had a record when it was marked and has had no `record` or `drop` since; so a dependent
  without a record is never returned by `take`, and a dependent with a replaced record has no mark of its earlier read.
- The marks hold each dependent once, in the order of its first marking since the last `take` that returned it.
- `take` returns a mark only when `selected` accepts it; the unaccepted marks keep their order.

### Termination

Each operation iterates a finite set once: the record of one dependent, the holders of one dependency or the marks.

### Complexity

With `n` the size of the dependent's earlier record, `m` the size of the new record, `h` the number of holders of the
dependency and `p` the number of marks, under constant expected hash cost: `drop` is O(n), `record` is O(n + m),
`mark` is O(h), `markDependent` is O(1), `dependentsOf` is O(1) and `take` is O(p) plus one call of `selected` per mark.
Each dependency membership is one set entry, so the space is O(total record size + marks). `record` of a dependent
whose record equals the earlier one repeats both costs; the index makes no comparison between records.
