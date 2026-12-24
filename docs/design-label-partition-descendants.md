# Label Partition Descendants Design

## Design Overview

- **Classes:** None. One top-level `inline` function `partitionDescendants` in `edu.jhu.cobra.commons.graph.poset` (file `PartitionDescendants.kt`).
- **Relationships:** The function filters a `Sequence<T>` of labeled items using caller-supplied `labelOf`, `partitionOf` and `ancestors` functions. It reads no `IPoset`, Graph or Storage directly; callers over a [Label hierarchy](glossary/glossary-labels.md#label-hierarchy) supply `IPoset.getAncestors` as `ancestors`.
- **Abstract:** None. Item, label and partition types `T`, `L` and `P` are type parameters.
- **Exceptions:** None of its own; an exception from a caller function propagates.
- **Dependency roles:** Stateless selection helper; callers supply item projection, partition projection and ancestor sequences.

The function holds no name from a caller's domain. It does not call `IPoset.inheritanceOrder` because `inheritanceOrder` materializes the full ancestor list and appends [`Label.INFIMUM`](glossary/glossary-labels.md#labelinfimum), whereas `partitionDescendants` tests strict ancestor membership lazily on the `Sequence<L>` returned by `ancestors` and stops as soon as `start` is seen, without requiring `IPoset` or allocating a list. Steps and bounds: [Label partition descendants](spec-label-partition-descendants.md).

## Function Specifications

### `partitionDescendants(items, start, labelOf, partitionOf, ancestors): List<T>`

Code: `poset/PartitionDescendants.kt`

- **Visibility:** Public `inline`.
- **Responsibility:** Select the items in `items` whose label is a strict descendant of `start` in the same partition, preserving input order.
- **Behavior:** Computes `partitionOf(start)` once, then tests each item in order with three short-circuiting checks: `label != start`, `partitionOf(label) == partition`, and `start in ancestors(label)`. Items satisfying all three are collected into the returned list in input order.
- **Input:** `items: Sequence<T>`, `start: L`, `labelOf: (T) -> L`, `partitionOf: (L) -> P`, `ancestors: (L) -> Sequence<L>`. **Output:** `List<T>` in input order, `emptyList()` when none match. **Errors:** None.
- **Cost:** One `partitionOf` call for `start`, one `labelOf` call per item, at most one `partitionOf` call per item with `label != start`, and one `ancestors` call per item that satisfies the first two checks; no list allocation when no item matches.
- **Verification:** `PartitionDescendantsTest` checks item order for multiple strict descendants, exclusion of `start` without calling `ancestors`, exclusion of another partition without calling `ancestors`, and exclusion of an unrelated label in the same partition.

## Exception / Error Types

The declaration introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.IPoset
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.partitionDescendants

fun descendantsInPartition(
    poset: IPoset,
    labels: Set<Label>,
    start: Label,
    partitionOf: (Label) -> Label,
): List<Label> =
    partitionDescendants(
        labels.asSequence(),
        start,
        labelOf = { it },
        partitionOf = partitionOf,
        ancestors = { poset.getAncestors(it) },
    )
```
