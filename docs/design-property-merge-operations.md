# Property Merge Operations Design

Algorithms: [Property merge operations](spec-property-merge-operations.md). The laws a graph declares: [Graph design](design-graph.md#graphmergelaws). Terms: [Member merge](glossary/glossary-merge.md#member-merge), [Equal-result merge](glossary/glossary-merge.md#equal-result-merge) and [Property merge](glossary/glossary-merge.md#property-merge).

## Design Overview

Code: `MemberMerge.kt`, `EqualResultMerge.kt`

- **Classes**: `MemberMergeOptions`, a data class of four flags; the rest are top-level functions of the package `edu.jhu.cobra.commons.graph`: `mergeMembers` and `memberMergeLaw` in `MemberMerge.kt`, `mergeEqualResults` in `EqualResultMerge.kt`
- **Relationships**: `mergeMembers` calls the internal `mergeMemberSets`, which `PosetTrait.mergeLabels` also calls; `memberMergeLaw` wraps `mergeMembers` as a `PropertyMergeLaw`; `NodeOwners.LAW` and `AbcEdge.LABELS_LAW` are built by `memberMergeLaw`; `mergeEqualResults` reads `WriterChange` and throws `MergeConflictException`
- **Abstract**: none
- **Exceptions**: `MergeConflictException`; the supplied `read`, `write`, `same` and `order` may throw their own errors, which the operations do not catch
- **Dependency roles**: Pure functions of their arguments. They read no storage and keep no state between calls; the caller owns the stored form of a value, the equality and the order.

A property whose writers merge by the members of a set, or by agreeing on a result, needs the same procedure whatever the value encodes. The operations hold the procedure and take the value-specific parts as parameters: how a stored value yields its members, how members become a stored value, when two stored values are equal and which of several equal values to keep. They know no member type, no language and no key name, and a caller with a per-call decode cache keeps the cache inside its own functions.

## Function Specifications

| Function | Behavior | Input | Output | Errors |
|----------|----------|-------|--------|--------|
| `mergeMembers` | Member merge of one stored value: the base members plus every writer's additions minus every writer's removals, with the key presence of `options`. | `base: V?`, `changes: Collection<WriterChange<V?>>`, `options`, `read: (V) -> Set<M>`, `write: (Set<M>) -> V` | `V?` | `MergeConflictException` |
| `memberMergeLaw` | The `PropertyMergeLaw` of `mergeMembers` over `IValue`. | `options`, `read: (IValue) -> Set<M>`, `write: (Set<M>) -> IValue` | `PropertyMergeLaw` | none of its own |
| `mergeEqualResults` | Equal-result merge: writers agree on a result under `same`; the least after-value under `order` is kept. | `base: V?`, `changes: Collection<WriterChange<V?>>`, `same: (V?, V?) -> Boolean`, `order: Comparator<in V>` | `V?` | `MergeConflictException` |

`mergeMemberSets` is internal: the member rule on plain sets, with a flag for removals. It is the common part of `mergeMembers` and `PosetTrait.mergeLabels`.

### MemberMergeOptions

Code: `MemberMergeOptions.kt`

Each flag is a named choice, and each caller states all four at one place.

| Flag | True | False | Callers |
|------|------|-------|---------|
| `applyRemovals` | Removals apply; an addition against a removal fails. | Additions-only union. | True: labels. False: owners. |
| `failOnCreateAndDelete` | One writer creating the key against another deleting it fails. | Not checked. | True: labels. False: owners. |
| `deleteDropsEmptyKey` | A merge with a deleting writer and no member left is an absent key. | The merged members are written. | True: labels. False: owners. |
| `createdEmptyKeyStays` | A key created with no member over an absent base is present with no member. | The key stays absent. | True: labels, owners. False: a caller whose absent base means no member. |

### Reads and writes

`mergeMembers` calls `read` for the base and for the before-image and after-image of each change, never for an absent key, and `write` only when the result is not the base object and not absent. It decodes nothing itself, so a caller that reads the same stored value more than once serves the repeats from its own per-call cache, and a caller that keeps a fast path for one writer on the base takes it before calling.

`mergeEqualResults` reads a value only through `same` and `order`. It has no fast path for a sole writer; a caller whose `same` is costly and whose base is often the before-image tests identity first.

### Callers

- `NodeOwners.LAW`: `memberMergeLaw` over the owner set, with the options of owners.
- `AbcEdge.LABELS_LAW`: `memberMergeLaw` over the stored label list, written sorted by label text.
- `PosetTrait.mergeLabels`: `mergeMemberSets` with removals applied.
- A caller outside this library builds its own `PropertyMergeLaw` with `memberMergeLaw`, or calls `mergeMembers` with a function pair that closes over per-call state.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.MemberMergeOptions
import edu.jhu.cobra.commons.graph.memberMergeLaw
import edu.jhu.cobra.commons.graph.mergeEqualResults

val additionsOnlyLaw = memberMergeLaw(
    MemberMergeOptions(
        applyRemovals = false,
        failOnCreateAndDelete = false,
        deleteDropsEmptyKey = false,
        createdEmptyKeyStays = false,
    ),
    read = { (it as SetVal).core },
    write = { SetVal(it) },
)
val merged = mergeEqualResults(base, changes, same = { a, b -> a == b }, order = StoredValueOrder)
```

## Open Gaps

- None.
