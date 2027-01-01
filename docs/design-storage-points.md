# Storage Point Reads

## Design Overview

- **Classes:** internal `EntityPointIndex`, its `EntityPresenceEffects` and `MetadataEffects` components, `StoredValues` and public `InterpretationStorage` in `commons-graph`.
- **Relationships:** `BufferStack` owns one point index. Entity entries, presence and metadata memberships, and the [relation component](#relation-selection) belong to that index. Segment records retain their values.
- **Exceptions:** required reads check presence, buffered node deletion checks ownership and [publication](spec-publication.md#algorithm-h-publish-a-group) checks the entire group before applying it.
- **Dependency roles:** the index selects existing records; the storage applies visibility and the underlying storage supplies an unbuffered value.

## Class / Type Specifications

### EntityPointIndex

`getNodeProperty`, `hasNodeProperty`, `getEdgeProperty(id, name)` and `hasEdgeProperty(id, name)` select the Write
buffer first and take no lock when it answers. A property they leave to the underlying storage takes the
[exclusive guard](design-storage-capabilities.md#read-scope) once, after the logical ID is translated. That one hold
covers the existence check, any required Edge structure, the Property family selection and the value.

`getNodeContent`, `getEdgeContent` and `getEdgeProperty(id, name, layer)` take the guard before they select a buffer, so
they hold it once even when a buffer answers. A thread without a hold enters them through a
[critical section](design-storage-concurrency.md#storage-critical-section), which releases the guard on a stack
overflow. Over a lock that reports no hold count they run as plain reads, whose release can fail on a stack overflow.
For every point read an outer hold of the thread suffices, including the hold of a Read scope.

`getNodeContents`, `getEdgeContents`, the adjacency, pair and exact reads of [Relation selection](#relation-selection),
`SuppliedReads.edgesBetween`, `getNodeRowKind`, `getEdgeRowKind`, `workSnapshot` and `bufferedCounts` take the guard
once in the same way and reuse an outer hold, so they also run inside a Read scope.

An explicit property edit, including a removal, supplies the same result under either family selection.
For an inherited member, a buffered anchor selects the Active layer. Without such an edit the underlying
Layered Storage applies its own family rules.

Plain entity existence, named properties and whole rows use the same per-entity entries, keyed by entity kind and logical ID. Each entry records presence effects, named property effects and ordered row effects. A newer addition or deletion takes precedence over an older property edit. Values remain in `EntityWrites` under the [stored-content contract](design-storage-fields.md); entries retain segment references and order only.

Adding or changing a property updates its named entry. Segment removal, held projection replacement, retirement and publication remove or rebuild only affected entries. Retirement reindexes a changed segment only while its remaining writes keep it live. Plain row entries reference the folded held-node projection; supplied row entries reference held visible copies with their original owners. Removing or refreshing a segment removes its visibility-specific entries.

The node-deletion ownership check selects that node's plain rows before testing its allocating buffer. The ACTIVE edge-row check selects that edge's plain rows before testing additions and edits. `StoredValues.node` selects the requested node's plain rows and reads its held projection when the node has no physical ID. These operations visit no segment that never wrote the selected entity. A supplied-node observation retains its existing owner; no metadata selection adds a supplied-node observation.

Whole-ID enumeration starts with the underlying IDs translated to logical IDs. For each entity kind the point index keeps one ordered reference per plain segment with an addition or deletion of that kind. The presence-write hooks register the segment at its existing point order. Removal and refresh remove the memberships before clearing that order. Held projections register only their visible node additions. Supplied copies and property-only writes register no memberships.

The read folds each selected segment in increasing point order, adding IDs before removing deleted IDs. It visits only those segments and their additions and deletions. A fixed set of presence writes therefore gives the same segment visit count as unrelated empty held projections are added. Whole-group reference validation retains its separate traversal.

Code: `storage/EntityPointIndex.kt`

### Relation selection

`RelationReads` checks node presence and translates stored edge IDs to logical IDs. It folds matching plain blocks from `RelationEffects` over the stored selection in point order. Surviving stored edges precede surviving additions. Direction and group, endpoint pair, triple and exact adjacency each select their own memberships. Supplied blocks retain their owners separately. A scalar pair or triple lookup checks the first stored match again on each read. A deleted first match requires the full matching selection.

Code: `storage/RelationReads.kt`

### MetadataEffects

Each name has a history of visible segment references keyed by point order. A repeated write in one segment replaces the value in that segment. Removing the last membership removes the history. Held metadata stays hidden from plain reads. A committed child contributes through its parent. Discarding the parent exposes the preceding values.

Code: `storage/MetadataEffects.kt`

## Function Specifications

- `InterpretationStorage.getMeta(name: String): IValue?` reads the latest visible write, including null. Only a key without a visible writer falls through to the base.
- `InterpretationStorage.setMeta(name: String, value: IValue?): Unit` records a value or a null deletion in the current segment, or writes directly to the base when no buffer is open.
- `InterpretationStorage.metaNames: Set<String>` starts with the base names and folds distinct visible metadata segments in increasing point order. Null removes a name. A later value restores it at the end.

## Exception / Error Types

Under the [storage error contract](design-storage-access.md#exception--error-types), a required entity read raises `EntityNotExistException` on absence. Metadata absence and deletion both give null. A buffered node deletion outside the innermost allocating buffer raises `IllegalStateException`. Refusal at H1–H10 leaves the storage, bindings and buffers intact and sends no notice.

## Caller Examples

Start with no open or held buffer.

```kotlin
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.graph.storage.InterpretationStorage

fun checkMetadata(view: InterpretationStorage) {
    view.setMeta("origin", StrVal("base"))
    val parent = view.openBuffer()
    view.setMeta("origin", null)
    check(view.getMeta("origin") == null && "origin" !in view.metaNames)
    val child = view.openBuffer()
    view.setMeta("origin", StrVal("child"))
    child.commit()
    check(view.getMeta("origin") == StrVal("child"))
    parent.discard()
    check(view.getMeta("origin") == StrVal("base"))
}
```
