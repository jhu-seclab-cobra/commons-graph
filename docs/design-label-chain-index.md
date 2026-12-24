# Label Chain Index Design

## Design Overview

- **Classes:** `LabelChainIndex<K, V>` in `edu.jhu.cobra.commons.graph.poset`, file `LabelChainIndex.kt`.
- **Relationships:** The class holds one map from a key to a map from a `Label` to a value. `nearest` walks the chain of one named parent with `firstOnChain` ([parent chain](design-parent-chain.md)), reading `IPoset.getParents` for each step. `getOrPut` reads and writes only the label it is given.
- **Abstract:** None. The class is final.
- **Exceptions:** None.
- **Dependency roles:** The poset and the parent key come from the caller at construction; the key type and the value type are type parameters. The caller decides what a value is and how a missing value is created.

The class serves a caller that records a value for a label and reads it from a label below, for example the arrivals at a node under the label of a branch, or the targets of an edge source under the label that opened it. Steps: [Label chain index](spec-label-chain-index.md).

## Class Specification

### `LabelChainIndex<K : Any, V : Any>(poset: IPoset, parentKey: String)`

Code: `poset/LabelChainIndex.kt`

- **Visibility:** Public final class. The index keeps no copy of the poset.
- **Responsibility:** Hold values by key and label and find the one under the nearest label of a chain.

| Member | Behavior |
|---|---|
| `nearest(key, label): V?` | The value of `key` under the first label of the chain from `label` that has one; null when no label has one or `key` has no value. The walk stops at the first value. |
| `inline getOrPut(key, label, create): V` | The value of `key` under `label` itself, recorded as `create()` gives it when absent. Labels above `label` are not read. |
| `isEmpty(): Boolean` | True when no value is recorded. |
| `clear()` | Removes every value. |

- **Chain:** `label`, then the parent of `label` under `parentKey`, and so on until a label has no parent under `parentKey`.
- **Input:** `K` has stable equality and hash code; the chain is finite.
- **Cost:** For `nearest`, probe the key map once and the Label map once per visited Label. Request parents only after a miss in that Label map. `getOrPut` is one read of the key map and one of the label map, and creates a map for a new key. `getOrPut` is `inline`, so `create` allocates no lambda object.
- **Errors:** None.
- **Verification:** `LabelChainIndexTest` covers a value under the label, a value up the chain, the nearest of two, no value, the single call of `create`, the clear and the emptiness test.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.poset.IPoset
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.LabelChainIndex

class Reaching(poset: IPoset) {
    private val reached = LabelChainIndex<String, MutableSet<String>>(poset, "fork")

    fun record(node: String, label: Label, from: String) {
        reached.getOrPut(node, label, ::LinkedHashSet).add(from)
    }

    fun at(node: String, label: Label): Set<String>? = reached.nearest(node, label)
}
```
