# Buffered Storage — Interpretation View

The view that lets a scoped evaluation read its own writes over a shared storage, and the records its buffers keep.
[`spec-publication.md`](spec-publication.md) states the retirement and publication contract of held buffers.

## Overlay view

`InterpretationStorage` is the view over one `RevertibleContentStorage`. With no buffer open a write goes to the underlying
storage; while a buffer is open every write lands in the innermost one. Plain reads apply the open and committed buffers'
writes in order and see each held buffer's added nodes with their properties. Inside a buffer, only a node the innermost
buffer added can be deleted, because a node deleted from the storage never comes back.

Each `InterpretationStorage` creates one [Storage origin](design-storage.md#storageorigin) for its logical rows.
The origin survives buffer publication. Two views of one base have distinct origins even when both expose the same
row number and Node ID. A row-preserving decorator of a view forwards that view's origin.

- The parts that only held buffers use (the held registry, the supplied reads and the publication merge laws) are built
  at the first holdable open or supplied read.
- A layer read of one edge follows what publication would leave: an edge a buffer added or changed is in the active layer
  with the properties the view shows, and any other edge has the rows the underlying storage holds for it.
- A revert of the underlying storage is translated into logical IDs and passed to the view's listeners; a revert while a
  buffer is open fails.

Code: `storage/InterpretationStorage.kt`

## Write buffers

A `WriteBuffer` is open until it is committed or discarded; a `HoldableBuffer` can also be held. A buffer opened while
another is open nests in it. Only the innermost open buffer commits: a nested commit hands its writes to the parent, and
the outermost commit publishes them. `BufferStack` discards the innermost buffer, a committed child of it that no retained
write refers to, or a held buffer.

A publication applies segments in write order, and inside a segment adds nodes, changes nodes, adds edges, changes edges,
deletes edges, deletes nodes and writes metadata, so an entity exists before its change and its edges go before a node.
An outermost commit runs [the admission checks](design-storage-publication.md#publication-admission) first; a refusal
leaves the buffer open with every write private.

Code: `storage/WriteBuffer.kt`, `storage/BufferStack.kt`

## Segments

A `Segment` is a run of consecutive writes by one buffer: the added, changed and deleted nodes and edges, the structures
of added edges and the metadata writes. `BufferStack.segments` lists the open buffers' writes and those of their
committed children in chronological order. A parent's write after a committed child's write stays after it.
Plain reads use the [held projections](#held-buffers) in hold order before this list.
A change of an entity the same segment adds folds into the added properties, so
one segment never both adds and changes an entity. `Allocations` replays segments and keeps the added entities still alive,
with their final images; a segment's removals take effect after its additions and changes have been visited.

Code: `storage/Segment.kt`, `storage/Allocations.kt`

## Logical IDs

`LogicalIds` names the entities of one kind. An entity of the underlying storage keeps its storage ID; an entity a buffer
adds takes a negative ID that stays its ID after publication, so a cache keyed by ID never sees it change. The binding of a
deleted stored entity stays, because a revert may bring the entity back; after a revert the bindings of absent entities
are dropped.

Code: `storage/LogicalIds.kt`

## Overlay entity reads and writes

`OverlayEntities` reads and writes one entity kind in logical IDs. The [point index](design-storage-points.md) selects the
segments that touch an entity. Its properties are those of the newest adding segment, or the stored ones, with the later
changes applied; one property read takes the newer of the newest write that adds or deletes the entity and the newest write
of that name. A write goes to the underlying storage when no buffer is open, else into the current segment, the point index
and the retirement index.

Code: `storage/OverlayEntities.kt`

## Held buffers

Only the outermost open buffer holds. `HeldBuffers` then takes its segments out of the plain reads and puts in their place
one projection segment with its alive added nodes. For supplied reads it keeps a copy of each segment with the added nodes
and edges, their later changes and deletions, and the changes to stored edges; a change to a stored node and a deletion of
a stored entity stay hidden. The point index and the relation reads select records from these copies in place of the held
segments. The registry keeps the originals and projections together under each held buffer in hold order.
A hold clears the list of open writes after moving the originals. Drop and refresh use the registry key directly, with no projection
position search or array shift. A held buffer is not discarded while another write refers to an entity it adds. After a
retirement only the held buffers whose segments changed are rebuilt, in hold order.

Code: `storage/HeldBuffers.kt`

## Before-images

`BeforeImages` records, for each property and metadata name a holdable buffer changes, the value the view showed before
the buffer's first write of it; publication merges against these values. A buffer that is not held records nothing while it
writes: a hold collects the keys in one pass over the segments of the buffer and its committed children. A publication or
retirement that replaces a value an open holdable buffer wrote pins the replaced value on that buffer's segments, and the
hold takes that value first, else the stored one. For a node only an earlier held buffer added, it reads the projections,
oldest first and each at most once. Pinning selects the open writers from the point histories of the moved property
and metadata keys, or from the row history for an added node. Work follows the moved keys, selected histories
and pinned values. Unrelated projections and unrelated open writes add no visits.

Code: `storage/BeforeImages.kt`

## Supplied reads

`SuppliedReads` also shows the edges held buffers added and their changes to edges, and returns with each value the buffers
that wrote an entity the value reads; a committed child is its own supplier. `SuppliedEdgeReads` offers the edge reads as
storage members, for a reader that holds only a graph's storage.

Code: `storage/SuppliedReads.kt`

## Work counters

`StorageWork` is a snapshot of the view's cumulative retirement, reference decoding and held-buffer work, counted by the
serial writer. `BufferedCounts` counts the writing roots, the original additions and edited rows, the held buffers and the
visible segments.

Code: `storage/StorageWork.kt`
