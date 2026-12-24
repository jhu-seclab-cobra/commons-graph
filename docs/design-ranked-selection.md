# Ranked Selection Design

## Design Overview

- **Classes:** None; the functions keep their state in locals of one call.
- **Relationships:** `leastRanked` picks the nearest of the ranked items that `rankedRecords` and `rankedRows` give. `leastRankedRecord` selects one record directly. `enumeratedRecords` and `enumeratedRows` serve reads that name no label. `leastRankOf` is the rank of one record over a set of labels, used by `rankedRecords`, `leastRankedRecord` and `rankedRows`.
- **Abstract:** None.
- **Exceptions:** None.
- **Dependency roles:** `Label` and `StorageLayer` name the label and the layer; caller functions supply the labels of a record in each layer, the rank of a label, the context of a label and the construction of a row.

The functions live in `edu.jhu.cobra.commons.graph.poset` in the core `commons-graph` module, in the files `RankedSelection.kt` and `LayeredRows.kt`. They name no record type: the record type `R` and the row type `W` are type parameters, and the rank of a label is a caller function, so a caller whose ranks come from the inheritance order of a poset, from a scope boundary or from a position supplies them as lambdas. A record is anything that holds labels in a visible layer, an active layer and a frozen layer; the layers are those of `StorageLayer`. Steps and bounds: [Ranked selection](spec-ranked-selection.md).

## Function Specifications

### `leastRanked(ranked: List<Pair<R, Int>>): List<R>`

Code: `poset/RankedSelection.kt`

- **Visibility:** Public.
- **Responsibility:** Keep the items at the least rank.
- **Behavior:** Every item whose rank equals the least rank stays, in input order; an empty list gives an empty list.
- **Cost:** Two passes and the result list.
- **Verification:** `RankedSelectionTest` covers ties and the empty list.

### `leastRankOf(labels: Set<Label>, rank: (Label) -> Int?): Int?`

- **Visibility:** Public `inline`.
- **Responsibility:** The least rank over the labels of one record in one layer.
- **Behavior:** `rank` runs once per label; a null rank does not count; the result is null when no label ranks.
- **Cost:** One `rank` call per label; no allocation.
- **Verification:** The ranking operations call `leastRankOf`. Enumeration and `leastRanked` use no such call.

### `rankedRecords(records, visible, frozen, rank): List<Pair<R, Int>>`

- **Visibility:** Public `inline`.
- **Responsibility:** Rank each record of one read by the labels of its visible layer and, when the visible layer does not decide, of its frozen layer.
- **Behavior:** A non-null visible rank decides when zero or when the record is alone. Otherwise consider frozen labels too.
- **Output:** The ranked records in input order; `leastRanked` gives the nearest.
- **Verification:** `RankedSelectionTest` covers a visible rank of zero, a lone record, and a record left open in its visible layer.

### `leastRankedRecord(records, owns, active, frozen, rank, contextOf): R?`

- **Visibility:** Public `inline`.
- **Responsibility:** Select the one record whose labels rank least, reading the active layer first.
- **Behavior:** A record that `owns` the read label has rank zero; the scan of the active layer stops at the first rank zero. Without a rank zero, the contexts of the active labels are collected and each frozen label of such a context is skipped; a record whose remaining frozen labels rank below the best active rank replaces the selection. Each scan keeps its first winner on ties. An equal frozen rank leaves the active winner in place.
- **Cost:** An active rank of zero skips context and frozen reads. A nonzero active winner still requires both checks.
- **Verification:** `RankedSelectionTest` covers the early stop, the written context and the tie.

### `rankedRows(records, alone, visible, active, frozen, rank, contextOf, row): List<Pair<W, Int>>`

Code: `poset/LayeredRows.kt`

- **Visibility:** Public `inline`.
- **Responsibility:** The rows each record of one group selects, with the layer that holds them.
- **Behavior:** See the spec; a row reports the visible labels of the least rank, or the held labels of that rank with the frozen layer when no visible label has it.
- **Verification:** `RankedSelectionTest` covers both layers, the written context and the visible layer that equals the frozen layer.

### `enumeratedRecords(records, visible, frozen): List<R>` and `enumeratedRows(records, visible, frozen, row): List<W>`

- **Visibility:** Public `inline`.
- **Responsibility:** The records, or the rows, under `Label.SUPREMUM`, else under `Label.INFIMUM`, else under every label.
- **Verification:** `RankedSelectionTest` covers the three cases.

## Exception / Error Types

The functions introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.leastRanked
import edu.jhu.cobra.commons.graph.poset.rankedRecords

// The nearest definition among records that hold labels in a visible and a frozen layer.
class Definition(val visible: Set<Label>, val frozen: Set<Label>?)

fun nearest(definitions: List<Definition>, distance: (Label) -> Int?): List<Definition> =
    leastRanked(rankedRecords(definitions, { it.visible }, { it.frozen }) { _, label -> distance(label) })
```
