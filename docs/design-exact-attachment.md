# Exact Attachment Design

## Design Overview

- **Classes:** None. Two public functions, extensions of `IStorage` in `edu.jhu.cobra.commons.graph.storage`, in the
  file `ExactAttachment.kt` beside `ExactAdjacencyStorage.kt`: `supportsExactAttachment` and the inline
  `attachExactOrNull`.
- **Relationships:** Both read `attachmentProjection` of [`ExactAdjacencyStorage`](design-exact-adjacency.md).
  `attachExactOrNull` calls `supportsExactAttachment` and then `attachExact`, and no other operation. It is the
  attachment counterpart of `readExactOutgoing` ([adjacency reads](design-adjacency-reads.md)).
- **Abstract:** None.
- **Exceptions:** None of its own; the `IllegalArgumentException` of `attachExact` for a key attached to another target,
  and whatever a lambda throws.
- **Dependency roles:** Helpers over `ExactAdjacencyStorage`.

A caller that attaches a child under an exact key uses the exact index only when its storage was constructed with the
projection it expects, and otherwise inserts the Edge by its ordinary route. These functions give that question one
answer, "supported or not", that the attachment and the capability check share. The check of a conflicting key stays
with `attachExact`, which fails before any mutation. Steps and bounds: [Exact attachment](spec-exact-attachment.md).

## Function Specifications

### `IStorage.supportsExactAttachment(projection)`

- **Visibility:** Public extension of `IStorage`.
- **Responsibility:** Tell whether attachment under a projection is available.
- **Behavior:** True when the storage is an `ExactAdjacencyStorage` whose `attachmentProjection` equals `projection`.
- **Input:** The projection the caller expects. **Output:** A Boolean. **Errors:** None.
- **Verification:** `ExactAttachmentTest` checks a supporting storage, an ordinary storage and a storage with another
  projection.

Code: `storage/ExactAttachment.kt`

### `IStorage.attachExactOrNull(projection, source, target, properties)`

- **Visibility:** Public inline extension of `IStorage`.
- **Responsibility:** Attach under a projection when the storage supports it, and report that it does not otherwise.
- **Behavior:** When `supportsExactAttachment(projection)` holds, call `source()`, `target()` and `properties()` in
  that order and return `attachExact` of the three results; otherwise return null and call none of the lambdas.
- **Input:** `source` and `target` give the rows; `properties` gives those of a new Edge and defaults to none. All
  three are lambdas, so that an unsupported call looks up no row and builds no map, and a failing lookup of the
  caller happens only when attachment is used. **Output:** The row ID of the attached Edge, or null for
  "unsupported". **Errors:** `IllegalArgumentException` from `attachExact`, before mutation.
- **Verification:** `ExactAttachmentTest` checks the new row, the repeated attachment, the properties, that no lambda
  runs when unsupported, and the failure for another target.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.storage.attachExactOrNull

// `contains` is the caller's projection; an ordinary storage makes the call return null.
val row = storage.attachExactOrNull(contains, { holder.storageId }, { child.storageId })
    ?: return insertOrdinaryEdge(holder, child)
```
