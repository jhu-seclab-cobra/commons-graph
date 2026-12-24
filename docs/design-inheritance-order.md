# Inheritance Order Design

## Design Overview

- **Classes:** None. One top-level extension function `IPoset.inheritanceOrder` in `edu.jhu.cobra.commons.graph.poset` (file `InheritanceOrder.kt`).
- **Relationships:** The function reads `IPoset.getAncestors` once and builds one list. A caller reads edges under a label and ranks the labels an edge carries by their position in the list.
- **Abstract:** None. The function is an extension, so every `IPoset` implementation, inside or outside the library, has it without a new member.
- **Exceptions:** None.
- **Dependency roles:** Helper over `IPoset` and the bounds [`Label.INFIMUM`](glossary/glossary-labels.md#labelinfimum).

The function holds no name from a caller's domain. It gives the order in which a read under a label looks at labels: the nearest first and the baseline last. Steps: [Inheritance order](spec-inheritance-order.md).

## Function Specifications

### `IPoset.inheritanceOrder(label: Label): List<Label>`

Code: `poset/InheritanceOrder.kt`

- **Visibility:** Public extension.
- **Responsibility:** List the labels a read under `label` inherits from, nearest first.
- **Behavior:** Returns `label`, then each proper ancestor other than `Label.INFIMUM` in the order `getAncestors` gives (breadth-first over the named parents), then `Label.INFIMUM`, each label once.
- **Input:** Any label, including `Label.INFIMUM` and a label with no recorded parents. **Output:** The list, never empty. **Errors:** None.
- **Cost:** One `getAncestors` call, one sequence and one list; the cost of the walk is the poset's.
- **Verification:** `InheritanceOrderTest` checks a diamond, a named parent that is `Label.INFIMUM`, a label with no ancestors, `Label.INFIMUM` itself and the single read of `getAncestors`.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.IPoset
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.inheritanceOrder

fun rankOf(poset: IPoset, read: Label): Map<Label, Int> =
    poset.inheritanceOrder(read).withIndex().associate { (position, label) -> label to position }
```
