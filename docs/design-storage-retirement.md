# Indexed Retirement

## Design Overview

- **Classes:** internal `RetirementIndex`, `RetirementRows`, `RetirementReferences`, `RetirementImages`, `RetirementRoots` and `Retirement`, in `commons-graph`.
- **Relationships:** `BufferStack` owns the original-write index for its view. `Retirement` uses selected final images and root membership to implement [Algorithm R](spec-publication.md#algorithm-r-retire). Plain/supplied point rows keep their existing visibility responsibility.
- **Exceptions:** invalid buffer state, missing allocation for an outside edit or an unresolved reference at R9. Each fails before mutation.
- **Dependency roles:** the index selects original records and reference memberships; the library computes reachability; writing buffers supply typed enumeration and whole-record selection.

Each original write owns its reference enumeration. The final image of a live allocation takes each property from its last writer, including the codec of that writer. Retirement needs both views to check outside dependencies and follow the surviving content.

Code: `storage/Retirement.kt`

## Class / Type Specifications

### RetirementIndex

`RetirementRows` records allocators, presence and property histories by logical ID. `RetirementReferences` indexes the names and edge dependencies of original segments. A hidden original write remains a dependency until its lifetime ends. An equal overwrite transfers provenance to its writer and a null property removes the corresponding reference.

Hold, retirement and discard flush dirty original slots. Callers must flush under the storage lock before removing identities needed by a codec. Each codec must resolve every name at the flush. Later enumeration reuses captured logical IDs after registry removal.

When a codec cannot resolve a name, the flush raises and the exception reaches the caller:

- A discard still closes its buffer. The rows, names, edge edits and dirty slots of the dropped segments leave the index with those segments. A dirty slot of a retained segment stays dirty, and the next flush decodes it or raises again. The discard of a held buffer then checks only which entities the retained writes change, delete or attach an edge to, since a retained write that cannot be decoded cannot be published either.
- A hold leaves its buffer open. The commit of an outermost buffer that deletes nodes flushes before its first change, so it also leaves the buffer open with every write private.

An index whose buffers are all closed therefore holds no row, name, edge edit or dirty slot, also after a failed flush.

A flush removes each segment from the pending set as soon as all its dirty slots have decoded. If decoding fails,
the failing segment keeps its full dirty slot list and later segments remain pending in order. A retry replaces
any counts already installed for the failing segment. It skips completed segments unless a new write marked them
again. `StorageCounters.flushSegmentVisits` counts each attempted segment, including the one that fails.

For D dirty slots a successful flush visits at most D segments and processes each slot once. Expected time is
O(1 + D + B + P + Q + C), where B is the cost of decoding current inputs, P counts previous references removed,
Q counts emitted references including duplicates and C is the total capacity of the dirty slot sets cleared.
Captured lists take O(Q) space for the refreshed slots. A clean flush visits no segment. The maintenance counter
charges one unit per slot, one per removal and two per emitted reference (capture and count update).

Code: `storage/RetirementIndex.kt`, `storage/RetirementRows.kt`

### RetirementImages

Invocation-local selected images use the original directory. Ordinary selection reads live additions only. Base identities require no buffered traversal. Each selected property comes from the final writer after the relevant presence effect, retaining that writer's codec even for an equal value. A null final property stays absent. `RetiredSegments` describes one superseded ownership subset, its ordered writes, additions and changed-node subjects. Candidate discovery enumerates only additions in that subset; closure requests further identities on demand. No whole retained allocation map is reconstructed.

For a dependency at R7a, `RetirementImages.getAllocatedEdge` reuses the live image. For a deleted edge it reads the allocator and structure from `RetirementRows` by edge ID and uses the same property histories starting at the addition. An edge added and deleted inside the request without an outside edit needs no property lookup. `Closure.keep` requires the creator's enumeration for explicit edge roots and selected creation records and follows both endpoints without it only at R7b. The creator enumerates the tag and each last writer enumerates its own surviving properties when it has an enumeration.

The selector receives the entire mathematical retained set: allocations outside the superseded subset, named roots and the growing reached identities. Membership reads use the directory and reached set. A selector that explicitly enumerates this whole set receives the same set and pays for its requested enumeration; it is not given a reduced set to obtain a cheaper answer.

Code: `storage/RetirementImages.kt`

### RetirementRoots

`retirementRoots` flushes dirty references and selects the segments of the submitted subtrees. `RetirementRoots` combines explicit node IDs with `RetirementReferences.outsideNames` for those exclusions. Membership checks either set without copying their union. Iteration yields the distinct union, equivalent to `roots + retainedNames(superseded)`. Edge IDs occupy a separate set. The [retirement call](spec-buffer-ownership.md#retirement-call) passes this collection to `retire` once and filters the released buffers from its input.

For either kind of roots, `RetirementReferences.hasOutsideReference` counts an editing or deleting segment once per edge. After the first empty selection, `Retirement` collects the unkept additions whose global count exceeds the count inside the request. It keeps those additions with their original owners and resumes selection on the remaining records. A buffer that keeps an addition stays under its parent or in its publication group. A later request reconsiders that addition only if it includes the allocating segment.

For indexed outside roots, direct references of unchanged outside records are already roots. Initial closure therefore selects superseded additions and changed-node subjects that those roots name, plus explicit roots requiring superseded images. Unchanged outside allocations need no payload traversal: their direct references are already represented by the same outside-name membership. Outside identities and committed root IDs still appear in the full selector set. A root whose property was changed by a superseded write is not skipped; its selected final image can reach superseded allocations. R9 still refuses a dropped identity named by an original outside write.

Code: `storage/RetirementReferences.kt`, `storage/RetirementRoots.kt`

### Held registry

Dropping a held buffer requires one owner lookup. Refresh requires one owner lookup per touched segment and rebuilds the selected entries in hold order. These counts exclude ordering, collection movement and pinning of before-images. Internal `StorageCounters.admissionFamilies` counts ordinary replay checks of held families. `admissionSegments` counts the original segments tested by required-content checks. `committedChildVisits` counts child slots examined during compaction. After a successful flush, discard probes global reference counts for its additions and subtracts its own original segments' contributions. For A additions, H with nonzero counts, and T original segments of the discarded buffer, this costs expected O(A + H × T) time and O(1) auxiliary space. Only a failed flush requires a structural scan of outside writes, counted by `discardSegments`.

## Function Specifications

- Public `InterpretationStorage.flushPendingReferences(): Unit` captures dirty original references when holding is enabled.
- Public `InterpretationStorage.retainedNames(superseded: Collection<WriteBuffer>): Set<Int>` flushes pending references, selects the excluded subtrees and materializes all node IDs named outside them, including committed nodes. It pays for all three operations.
- Public `InterpretationStorage.retirementRoots(superseded: Collection<WriteBuffer>, roots: Collection<Int>, edges: Collection<Int> = emptySet()): Collection<Int>` supplies a single serial retirement of the same subset in the same view. It combines outside names with explicit node roots and keeps edge roots separate. [Algorithm R](spec-publication.md#algorithm-r-retire) defines the work of selection and release.
- Public `InterpretationStorage.retire(superseded: Collection<WriteBuffer>, roots: Collection<Int>): List<WriteBuffer>` returns the released buffers, children first.

## Exception / Error Types

`IllegalStateException` precedes pruning and notification for invalid states, mismatched indexed roots, missing required creator enumeration, a missing allocator at R7b or an outside dependency at R9. The checks include endpoints, edits, deletions, properties, edge types and metadata. Work counters confer no permission to remove outside writes.

## Caller Examples

For a view, superseded buffers and separate sets of surviving node and edge IDs, pass the roots directly to the same view.

```kotlin
val roots = view.retirementRoots(previous, nodeIds, edgeIds)
val released = view.retire(previous, roots)
```

The same retirement engine accepts an ordinary `Collection<Int>` when a caller supplies all its roots explicitly.

## Open Gaps

- **Separate retirement requests.** Under one parent, A adds e with p = 1 and B deletes e or changes p to 2. Retire A, then B alone with no roots. The second request removes B's edit and exposes A's p = 1. Committing the parent stores e. Retiring A and B together removes e. A request examines only the submitted subtrees, so an earlier retained allocator outside them is not reconsidered.
- **Hidden references during ordinary commit.** Keep an unrelated empty held buffer. Under an open parent, A adds x and an edge whose ref names x. B clears ref, redirects it to a stored node or overwrites it with equal bytes under a codec that names no node. Retire A without explicit roots. The final edge image can omit x while A's original slot still names it. Ordinary admission checks that slot and can reject the parent commit. The same mismatch can occur with an internally deleted x and a retained node naming it.
- **Binding after withdrawal.** With an unrelated held buffer, A registers a name. The parent writes a property naming it, commits a separator child, discards A and clears the property. B registers the spelling with a new ID. Retirement can drop B’s ID because the original slot captured A’s ID. Ordinary admission can then fail to resolve the spelling.
- **Merge inputs after pruning.** Start with stored p = 0. Hold T writing 1. Under open P commit child A writing 2, publish T, write 3 in P, retire A, then hold P. P can publish 3 against 1. Holding P before retiring A instead preserves 0 and conflicts. Retiring a metadata-only writer can likewise remove a conflicting input when two held writers set an absent key to different values. Retirement preserves the surviving writes, without preserving the merge outcome of an omitted retirement.

### Pending references at a forced flush

A forced flush can precede creation of a referenced identity even if the caller later clears the slot. Capturing unresolved names across that boundary remains unsupported.
