# Label path index

Declaration: [Label path index design](design-label-path-index.md). The index maintains a many-to-one relation over [`Label`](glossary/glossary-labels.md#label) values and requires no `IPoset`, Graph or Storage instance.

## Indexing entered labels by path

### Problem

Maintain a many-to-one map `paths` from entered labels to path labels together with its inverse map `enteredByPath` from each path label to its entered labels in insertion order, keeping both directions consistent across additions and clears with constant-time hash operations.

### Steps

1. `isEmpty()`: return `paths.isEmpty()`.
2. `clear()`: clear `paths` and `enteredByPath`.
3. `add(entered, path)`: put `paths[entered] = path` and take the previous value `previous`.
   a. If `previous == path`, return without modifying `enteredByPath`.
   b. If `previous != null`, remove `entered` from `enteredByPath[previous]` and remove `previous` from `enteredByPath` if its set becomes empty.
   c. Add `entered` to `enteredByPath[path]`, creating a `LinkedHashSet` when absent.
4. `pathOf(entered)`: return `paths[entered]`.
5. `enteredOf(path)`: return `enteredByPath[path]` or the empty set when absent.

### Invariants

- `paths[entered] == path` if and only if `entered in enteredByPath[path]`.
- Every set in `enteredByPath` is non-empty, contains each entered label at most once, and preserves insertion order.
- An entered label belongs to at most one path set at any time.

### Termination

Each operation performs a fixed number of hash map and hash set lookups and updates with no iteration.

### Complexity

- `isEmpty`, `pathOf`, `enteredOf`: O(1) expected time, zero allocation.
- `add`: O(1) expected time; two hash map/set updates for a new pair, one lookup when re-adding the same pair.
- `clear`: O(V) for V recorded pairs.
- Space: O(V) for V recorded entered labels.
