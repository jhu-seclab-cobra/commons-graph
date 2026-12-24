# Property merge by rank

## Design Overview

The public function `rankedMergeLaw` in `commons-graph`, package `edu.jhu.cobra.commons.graph`, builds a [PropertyMergeLaw](design-graph.md#propertymergelaw-and-writerchange). The caller supplies the decoder and order. The law selects an existing stored value without reading or writing Storage.

## Function Specifications

### `rankedMergeLaw(rankOrDefault: (IValue?) -> R, order: Comparator<in R>): PropertyMergeLaw`

Code: `RankedMerge.kt`

- **Input** — Both arguments must be pure. `rankOrDefault` validates each stored value and gives a default rank for `null`. Under the total order `order`, distinct present values must have distinct ranks. Otherwise a tie between different values would make the result depend on writer order.
- **Behavior** — The returned law applies [the maximum rule](spec-ranked-merge.md#steps) to the base and the after-images. It retains the earlier object on a tie, starting with the base.
- **Output** — A reusable law whose `merge` returns the chosen `IValue` or `null` when no candidate is present.

## Exception / Error Types

The law propagates decoder and comparator exceptions unchanged, including a decoder failure on a before-image alone.

## Caller Examples

```kotlin
val law = rankedMergeLaw(
    rankOrDefault = { value -> if (value == null) "" else (value as StrVal).core },
    order = naturalOrder(),
)
val written = StrVal("b")
val result = law.merge(StrVal("a"), listOf(PropertyChange(null, written)))
check(result === written)
```
