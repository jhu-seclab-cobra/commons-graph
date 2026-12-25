# Buffered Storage — Publication Mechanism

[`spec-publication.md`](spec-publication.md) states the contract of retirement and group publication. This page states how
a publication group and an ordinary commit are checked, merged and reported.

## Reference enumeration

`ReferenceEnumeration` is the caller's typed enumeration of the logical node IDs that a node or edge property, an edge
type or a metadata value names. The storage consumes it while it retains, publishes and protects buffer writes, and it
holds no phase policy, so the caller decides which content is required. The storage keeps no schema tags: its
original-write reference index holds the enumerated logical IDs apart from the payloads.

- `resolveNode` maps a graph node name to its logical ID and returns null by default.
- `inContent` reads an admitted property and by default enumerates its snapshot through `inProperty`.
- `isRequiredContent(record, retained)` is a pure selector over a whole node or edge `ContentRecord` and the retained node
  set. A record converts a property to a value only when the selector reads it, so a selector pays for the properties it
  reads.

Code: `storage/ReferenceEnumeration.kt`

## Group image

`GroupImage` folds the original segments of the publishing buffers in write order. It keeps the alive added allocations
with their final images, and for each entity the group did not add, each property and each metadata name, one change per
outermost buffer: from the before-image of that writer's first write to the value of its last write, paired with the
buffer that wrote last. A deletion of such an entity drops its changes. `references()` lists the node IDs that the alive
allocations, the changes and the metadata name, each with the record naming it, as the codec of the last writer reads
them. A null after-value names nothing.

Code: `storage/GroupImage.kt`

## Publication planning

`PublicationPlanner.plan` runs under the storage lock and changes nothing, so a failed check leaves the view, the buffers,
the ID bindings and the underlying storage as they were. It checks that every buffer of the group is held, builds the
group image, checks that every named node and every changed or deleted entity is stored or added by the group, and applies
[exact adjacency admission](spec-publication.md#exact-admission). It then writes one normalized segment:

- each changed property and metadata name merges the writers' changes with the stored value, and a merged value equal to
  the stored one is left out
- added edges of one (source, destination, type) triple become one write into the stored edge of that triple when the
  group does not delete it, else into the first added edge; the other added IDs are touched and never bound

`WriteMerge` supplies the laws: the graphs' node and edge property laws and one law per metadata name, equal-or-fail by
default. A law that implements `ContentMergeLaw` merges admitted `PropertyValue`s directly. Any other law merges value
snapshots, and a result that is one of those snapshots keeps the admitted value it came from. Last, the planner refuses a
segment that removes or invalidates what a held buffer outside the group, or an open buffer, wrote or requires.

Code: `storage/WriteMerge.kt`, `storage/ContentMergeLaw.kt`

## Publication admission

The checks shared by publication and by an outermost ordinary commit while buffers are held read the underlying storage by
logical ID.

`RequiredContent` decides whether an effect invalidates a held family: it removes something the family's writes depend on,
or it deletes, or changes to a different value, a stored record that a codec of the family selects as required content.
The selector reads the nodes the family's original segments name, taken from the original-write index, and the endpoints
of the stored edges the family changes or deletes, so an admission enumerates no payload of the family. An equal write
invalidates nothing, records are compared only when an effect differs from a stored value, and no merge law decides what
is required.

`FamilyAdmission` checks an ordinary outermost commit before it changes anything. It replays the records chronologically:
every changed or deleted entity and every endpoint of an added edge must be held at that point, and no effect may
invalidate a held buffer's needs. Every node a written value names must be stored or alive in the family at the end. It
applies no normalization, edge coalescing or merge law. Only entity deletions, metadata removals and unequal stored
changes can invalidate outside writes. Without removals, the ordinary check looks for the first unequal stored
record before visiting any family. If it finds none, it skips the held registry. Otherwise the first family that asks a
selector consumes that record and continues with the same iterator; a family without writes or without a selector reads
no record. Each later family that asks a selector starts at the beginning because its selector can
require any record regardless of its ID or endpoints. With removals, each family checks dependencies before comparing
stored content.

`ExactAdmission` runs only when the underlying storage has an adjacency projection. For each (source, kind, key) that the
submitting segments touch, all surviving added edges must lead to one target, and every root that writes the key must
itself remove each stored edge with another target.

Code: `storage/PublicationAdmission.kt`

## Touched-entity audit

`DiscardAudit` classifies the entities a hold, a discard, a retirement or a publication touches. It reads which of them the
view shows, and the edge structures, before the operation changes the view, and reads again after it. The notice reports as
removed the entities present before and absent after, and as restored the entities present after. An entity absent both
times is named by neither side.

Code: `storage/DiscardAudit.kt`
