# Label Naming and Claim Design

## Design Overview

- **Classes:** None. Two top-level functions in `edu.jhu.cobra.commons.graph.poset`: `derivedLabel` (file `DerivedLabel.kt`) and the extension `IPoset.claimChild` (file `LabelClaim.kt`).
- **Relationships:** `derivedLabel` names a [`Label`](glossary/glossary-labels.md#label) from a kind, a base label and name parts; `claimChild` records a label under a base in an `IPoset` or reuses it. A caller names a label, then claims it. `derivedLabel` reads no poset.
- **Abstract:** None. `claimChild` is an extension over `IPoset.getParents` and `IPoset.setParents`, so every `IPoset` implementation, inside or outside the library, has it without a new member.
- **Exceptions:** `IllegalStateException` from `claimChild` for a label recorded under another base.
- **Dependency roles:** `derivedLabel` uses `framedDigestHex` ([framed digest](design-framed-digest.md)) and `String.encodeGeneralizedUtf8` of commons-value.

The functions hold no name from a caller's domain: the caller states the kind text, the parent key and the parents. Steps: [Label naming and claim](spec-label-claim.md).

## Function Specifications

### `derivedLabel(kind: String, base: Label, vararg parts: String): Label`

Code: `poset/DerivedLabel.kt`

- **Visibility:** Public.
- **Responsibility:** Name the label a kind, a base and name parts identify, the same text for the same inputs.
- **Behavior:** Returns `Label("<kind>_<digest>")`, where `<digest>` is `framedDigestHex` with 16 bytes over the generalized UTF-8 of `base.core` followed by each of `parts`.
- **Input:** Any texts; `parts` may be empty. **Output:** The label. **Errors:** None.
- **Verification:** `LabelClaimTest` checks the text against `framedDigestHex`, equal inputs, a different part or base, and the separation of part lists.

### `IPoset.claimChild(label: Label, baseKey: String, base: Label, parents: () -> Map<String, Label>): Label`

Code: `poset/LabelClaim.kt`

- **Visibility:** Public extension.
- **Responsibility:** Record `label` as the child of `base` under `baseKey` with the other parents, or reuse it, and refuse a label that two derivations would share.
- **Behavior:** A label with no recorded parents takes the map `parents` returns, which is called once, and is returned. A label with recorded parents is returned unchanged, with `parents` not called, when its parent under `baseKey` is `base`.
- **Errors:** `IllegalStateException` with the message `Label <core> is recorded under <baseKey> <recorded core>, not under <base core>` when that parent is another label or absent.
- **Caller must supply:** a map that holds `base` under `baseKey`; the function does not check the map.
- **Verification:** `LabelClaimTest` checks the first claim, the reuse and the failure with its message.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.IPoset
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.claimChild
import edu.jhu.cobra.commons.graph.poset.derivedLabel

fun step(poset: IPoset, parent: Label, owner: String, index: Int): Label {
    val label = derivedLabel("step", parent, owner, index.toString())
    return poset.claimChild(label, "fork", parent) { mapOf("fork" to parent) }
}
```
