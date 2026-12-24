# Counted Label History Design

## Design Overview

- **Types:** `LabelCollapseLog`, `LabelOwnEntry`, `LabelOriginReads`, `LabelHistory`.
- **Relationships:** `LabelHistory<O>` derives visible [`Label`](glossary/glossary-labels.md#label) sets, reached counts, and implied origins from its stored state and a caller-supplied `LabelCollapseLog`. Origin-specific operations read and relabel `O` through a caller-supplied `LabelOriginReads<O, W>`.
- **Abstract:** `LabelCollapseLog` (implemented by the caller's collapse log) and `LabelOriginReads<O, W>` (implemented per origin type).
- **Exceptions:** `IllegalArgumentException` from `LabelHistory.write` on a cut label and from `LabelHistory.remove` on an invisible label.
- **Dependency roles:** Immutable data holders: `LabelOwnEntry`, `LabelHistory`. Caller-supplied contracts: `LabelCollapseLog`, `LabelOriginReads`. None of these types read a Graph, `IPoset`, or Storage.

The declarations live in `edu.jhu.cobra.commons.graph.poset` in the core `commons-graph` module. A fact stores only its own labels with collapse counts, its cut labels, and caller origins with their recorded label count. Collapses record links in `LabelCollapseLog` rather than copying labels onto every fact; visibility and implied origins follow from traversing those links. Algorithm steps and complexity bounds: [Counted label history](spec-label-history.md).

## Class / Type Specifications

### `LabelCollapseLog`

Code: `poset/LabelCollapseLog.kt`

- **Visibility:** Public interface.
- **Responsibility:** Supply the collapse parent, current collapse count, and per-collapse parent count for each `Label`.
- **Methods:**
  - `parent(label: Label): Label?` — the collapse parent of `label`, or null when `label` never collapses.
  - `count(label: Label): Int` — the number of collapses `label` has stored (0 before its first collapse).
  - `link(label: Label, k: Int): Int?` — the parent's collapse count when collapse `k` (0-based) of `label` occurred, or null when no such collapse exists.

### `LabelOwnEntry(first: Int, latest: Int?)`

Code: `poset/LabelOwnEntry.kt`

- **Visibility:** Public data class.
- **Responsibility:** Hold the collapse counts of one own `Label` on a fact: `first` (count at first record) and `latest` (count at latest own write, or null when only a removal promoted the label to own).

### `LabelOriginReads<O, out W>`

Code: `poset/LabelOriginReads.kt`

- **Visibility:** Public interface.
- **Responsibility:** Project a caller origin `O` without coupling `LabelHistory` to any domain origin or writer type.
- **Methods:**
  - `labelOf(origin: O): Label` — the label at which `origin` was recorded.
  - `writerOf(origin: O): W` — the writer carried by `origin`.
  - `atLabel(origin: O, label: Label): O` — the origin with the same writer as `origin` under `label`.

### `LabelHistory<O>(own, cuts, origins)`

Code: `poset/LabelHistory.kt`

- **Visibility:** Public data class.
- **Responsibility:** Represent the immutable counted label history of one fact and compute visibility, origin chains, front labels/writers, writes, removals, and heals against a `LabelCollapseLog`.
- **State:** `own: Map<Label, LabelOwnEntry> = emptyMap()`, `cuts: Set<Label> = emptySet()`, `origins: Map<O, Int> = emptyMap()`. `origins` is preserved unchanged by `write`, `remove`, and `heal` so callers and codecs treat it opaquely.
- **Properties and methods:**

| Member | Behavior | Input | Output | Errors |
|--------|----------|-------|--------|--------|
| `stored` | Own labels union cut labels | -- | `Set<Label>` | -- |
| `reach(log)` | BFS over `(label, count)` pairs reached from `own` through non-cut links | `log` | `Map<Label, TreeSet<Int>>` | -- |
| `visible(log)` | Visible labels; returns `own.keys` without traversal when `cuts` is empty and no own count links on | `log` | `Set<Label>` | -- |
| `originChains(log, originReads)` | Every `(origin, (label, count))` pair reached along each origin's non-cut chain | `log`, `originReads` | `List<Pair<O, Pair<Label, Int>>>` | -- |
| `visibleOrigins(log, originReads)` | Distinct origins relabeled to each label their chains reach | `log`, `originReads` | `Set<O>` | -- |
| `write(log, label)` | Returns a copy recording `log.count(label)` as `latest` (and `first` if absent) | `log`, `label` | `LabelHistory<O>` | `IllegalArgumentException` if `label in cuts` |
| `remove(log, removed)` | Removes visible `removed`, promotes its parent at the minimum linked count, cuts children whose collapse implied `removed`, and returns null if no own label stays | `log`, `removed` | `LabelHistory<O>?` | `IllegalArgumentException` if `removed` not visible |
| `heal(log, label)` | Adds `parent(label)` at `count(parent)` when `label` is visible and its parent is not; otherwise returns `this` | `log`, `label` | `LabelHistory<O>` | -- |
| `frontLabels(log)` | Uncut labels reached at their current `count(label)` | `log` | `MutableSet<Label>` | -- |
| `frontWriters(log, originReads)` | Per uncut label reached at `count(label)`, the writers whose origin chains reach it there | `log`, `originReads` | `MutableMap<Label, MutableSet<W>>` | -- |

- **Verification:** `LabelHistoryTest` covers unlinked fast-path visibility, single and chained collapses, repeated collapses, cut labels, write count updates, removals (cutting, parent promotion, null result, invisible guard), heal and no-op identity, origin chains, and front queries.

## Exception / Error Types

| Exception | When raised |
|-----------|-------------|
| `IllegalArgumentException` | `write` with `label in cuts`; `remove` with a label not in `reach(log)` |

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.LabelCollapseLog
import edu.jhu.cobra.commons.graph.poset.LabelHistory
import edu.jhu.cobra.commons.graph.poset.LabelOriginReads

data class Origin(val label: Label, val writer: String)

object OriginReads : LabelOriginReads<Origin, String> {
    override fun labelOf(origin: Origin): Label = origin.label
    override fun writerOf(origin: Origin): String = origin.writer
    override fun atLabel(origin: Origin, label: Label): Origin = Origin(label, origin.writer)
}

// Given a LabelCollapseLog `log` where `branch` collapsed once into `root`:
val history = LabelHistory<Origin>().write(log, Label("branch"))
val visible: Set<Label> = history.visible(log)
val origins: Set<Origin> = history.copy(origins = mapOf(Origin(Label("branch"), "w1") to 0))
    .visibleOrigins(log, OriginReads)
```
