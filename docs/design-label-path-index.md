# Label Path Index Design

## Design Overview

- **Classes:** Public `LabelPathIndex` in `edu.jhu.cobra.commons.graph.poset` (file `LabelPathIndex.kt`).
- **Relationships:** None; the class stores [`Label`](glossary/glossary-labels.md#label) pairs directly and reads no `IPoset`, Graph or Storage instance.
- **Abstract:** None.
- **Exceptions:** None.
- **Dependency roles:** Data holder with paired inverse maintenance: `LabelPathIndex`. Callers decide which labels represent paths and entered labels, and when to record or clear pairs.

The index maintains a many-to-one relation from each entered label to one path label together with its ordered inverse from each path label to the entered labels recorded under it. Steps and invariants: [Label path index](spec-label-path-index.md).

## Class / Type Specifications

### `LabelPathIndex`

Code: `poset/LabelPathIndex.kt`

- **Visibility:** Public.
- **Responsibility:** Keep each entered label's path label and each path label's ordered set of entered labels consistent across additions and clears.
- **State:** Two private maps: `paths` (`HashMap<Label, Label>`) from entered label to path label, and `enteredByPath` (`HashMap<Label, LinkedHashSet<Label>>`) from path label to its entered labels in insertion order.
- **Methods:** `isEmpty`, `clear`, `add`, `pathOf`, `enteredOf`.
- **Lifetime:** Owned by one caller scope; entries stay until replaced by another `add` of the same entered label or cleared by `clear`.
- **Threading:** Not synchronized; one owner mutates and reads the index.

## Function Specifications

### `isEmpty(): Boolean`

- **Visibility:** Public.
- **Responsibility:** Report whether the index holds no pairs.
- **Output:** `true` when empty, `false` otherwise. **Errors:** None.

### `clear()`

- **Visibility:** Public.
- **Responsibility:** Remove every pair from both directions together.
- **Output:** None. **Errors:** None.

### `add(entered: Label, path: Label)`

- **Visibility:** Public.
- **Responsibility:** Record `entered` under `path`.
- **Behavior:** Maps `entered` to `path`. Re-adding the same `(entered, path)` pair keeps one entry and preserves its insertion position under `path`. When `entered` previously mapped to another path, removes `entered` from that earlier path's entered set (dropping the set when empty) before adding `entered` to `path`.
- **Input:** Two labels. **Output:** None. **Errors:** None.

### `pathOf(entered: Label): Label?`

- **Visibility:** Public.
- **Responsibility:** Look up the path label recorded for `entered`.
- **Output:** The recorded path label, or `null` when `entered` is absent. **Errors:** None.

### `enteredOf(path: Label): Set<Label>`

- **Visibility:** Public.
- **Responsibility:** Read the entered labels recorded under `path` in insertion order.
- **Output:** A view of the ordered set, or an empty set when `path` has no entered labels. **Errors:** None.
- **Verification:** `LabelPathIndexTest` checks additions and lookups, insertion order, absent keys, duplicate pairs, reassigning an entered label to another path, and `clear`.

## Exception / Error Types

No exception type is introduced.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.LabelPathIndex

val index = LabelPathIndex()
val path = Label("path")
val first = Label("first")
val second = Label("second")
index.add(first, path)
index.add(second, path)
check(index.pathOf(first) == path)
check(index.enteredOf(path).toList() == listOf(first, second))
```
