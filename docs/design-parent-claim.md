# Parent Claim Design

## Design Overview

- **Classes:** `ParentClaimPoset` in `edu.jhu.cobra.commons.graph.poset`, file `ParentClaimPoset.kt`.
- **Relationships:** `ParentClaimPoset` implements `IPoset` over another `IPoset`. It forwards `allLabels`, `resolveLabelId`, `getParents`, `getAncestors` and `compare` through Kotlin delegation (`IPoset by base`) and overrides `setParents` only.
- **Abstract:** None. The class is final.
- **Exceptions:** `IllegalStateException` from `setParents` for a label whose recorded parents differ from the ones given.
- **Dependency roles:** The base poset holds every label and parent; the class keeps no state.

A caller that hands a poset to code which may state the parents of a label more than once, from several derivations that name the same label, gives that code a `ParentClaimPoset`: the first statement fixes the parents and an equal repeat is harmless. [`claimChild`](design-label-claim.md) gives the same rule for one parent key; this class gives it for the whole parent map and for every writer of the poset. Steps: [Parent claim](spec-parent-claim.md).

## Class Specification

### `ParentClaimPoset(base: IPoset) : IPoset`

- **Visibility:** Public final class.
- **Responsibility:** Make the parents of a label write-once for every writer that goes through this view.
- **Behavior of `setParents(label, parents)`:** Reads `base.getParents(label)`. With no recorded parents, calls `base.setParents(label, parents)`. With recorded parents equal to `parents`, writes nothing. With other recorded parents, throws `IllegalStateException` and leaves them unchanged.
- **Behavior of the other members:** The result of the same call on `base`.
- **Input:** `parents` is compared as a map, so the order of its entries does not matter. A call with an empty `parents` for a label with no parents writes it to `base` like any other call.
- **Cost:** One `getParents` read per `setParents` call and one write for a label with no parents; the other members add no work.
- **Errors:** `IllegalStateException` whose message names the label and states that its recorded parents differ.
- **Verification:** `ParentClaimPosetTest` covers the first write, the equal repeat, the different parents and the forwarded reads.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.poset.IPoset
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.ParentClaimPoset

fun claimTwice(base: IPoset, label: Label, parent: Label) {
    val view = ParentClaimPoset(base)
    view.setParents(label, mapOf("fork" to parent))
    view.setParents(label, mapOf("fork" to parent)) // equal repeat: no write
}
```
