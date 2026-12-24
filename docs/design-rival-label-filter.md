# Rival Label Filter Design

## Design Overview

- **Classes:** None. One top-level function `onlyRivalLabels` in `edu.jhu.cobra.commons.graph.poset` (file `RivalLabelFilter.kt`).
- **Relationships:** The function wraps a caller's three-valued classification `(K, Label) -> Boolean?` with one memo map per key and returns a predicate `(Collection<Label>) -> Boolean` over the labels of one record. It reads no `IPoset`, Graph or Storage directly; the caller supplies any poset or label derivation inside `classify`.
- **Abstract:** None. Key type `K` is a type parameter; labels are [`Label`](glossary/glossary-labels.md#label).
- **Exceptions:** None of its own; an exception from `classify` propagates.
- **Dependency roles:** Memoized predicate builder; callers supply the keys and classification rule.

The function holds no name from a caller's domain. It does not call `derivedLabel`, `IPoset.claimChild` or `IPoset.inheritanceOrder` because label naming and parent lookup belong to the caller's `classify` rule, not to the memoized three-valued exclusion itself. Steps and bounds: [Rival label filter](spec-rival-label-filter.md).

## Function Specifications

### `onlyRivalLabels(keys: List<K>, classify: (K, Label) -> Boolean?): (Collection<Label>) -> Boolean`

Code: `poset/RivalLabelFilter.kt`

- **Visibility:** Public.
- **Responsibility:** Build a memoized predicate that holds when a record's labels contain at least one rival label (`false`) and no matching label (`true`) for some key in `keys`.
- **Behavior:** Keys are tried in list order until one holds. For each key reached, every label in the record is classified before checking whether `false` is present and `true` is absent. Each key keeps one `HashMap<Label, Boolean?>` checked by key membership (`in`), so `null` classifications are cached and not recomputed.
- **Input:** `keys: List<K>`, `classify: (K, Label) -> Boolean?` (`true` for the key's own class, `false` for a rival class, `null` for neither). **Output:** `(Collection<Label>) -> Boolean`. **Errors:** None.
- **Cost:** Cache each classification by key position and Label. Equal keys at distinct positions have independent caches.
- **Verification:** `RivalLabelFilterTest` checks a cached `null` classification, a record with only rival labels (with and without unclassified labels), a record with own and rival labels or no rival labels, and key evaluation order.

## Exception / Error Types

The declaration introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.onlyRivalLabels

val hidden =
    onlyRivalLabels(listOf("k1", "k2")) { key, label ->
        when {
            !label.core.startsWith("${key}_") -> null
            label.core == "${key}_own" -> true
            else -> false
        }
    }
check(hidden(setOf(Label("k1_other"))))
check(!hidden(setOf(Label("k1_own"), Label("k1_other"))))
```
