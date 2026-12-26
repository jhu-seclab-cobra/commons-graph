# Buffered Storage — Retirement and Publication

`InterpretationStorage.retire` prunes superseded writes using [original writes and selected images](design-storage-retirement.md). `InterpretationStorage.publish` applies a publication group, the complete set H of held buffers the caller submits together. Each outermost buffer is one writer of a key across its committed children.

An ordinary outermost commit checks configured exact adjacency at H7a even when no buffer is held. While any buffer is held, it also checks H6, H7 and H10 against every record its chronological replay will execute. Admission precedes finalization and replay. Ordinary commit skips H8 and H9 and replays without coalescing or merging. Refusal leaves the root open and innermost, its writes private and storage unchanged. No notice fires. The caller can discard it or retry after publication or release.

---

## Algorithm R: Retire

### Problem

**Input:** Superseded buffers (held, or committed into a parent) and the node and edge IDs the surviving values, contributions and retained writes still name (the roots).
**Output:** The view with every unreachable write of the superseded buffers removed, the buffers left without a write released, and one `RevertNotice`.
**Correctness condition:** Retain the closure of the roots and required creation content before extending it with additions that outside segments edit or delete. Retain each such edge with its endpoints and typed references, leaving the outside writes in place. Endpoint reachability alone does not keep a superseded edge. Fail before any change if a retained write would refer to a dropped allocation.

### Steps

```
R1.  reject buffers other than held or committed children. Collect their subtrees in write order as segments s.
     Flush dirty references and reject indexed roots for another subset.
R2.  alive = the live allocations with their final images across all currently retained segments, including s
R3.  seed reached with node roots, including committed identities. Queue their live allocations for marking.
     For each rooted live edge added by s, require its creator’s enumeration before keeping it. Reach both endpoints
     and nodes named by its tag and final properties. Each reach adds the ID and queues its live allocation.
R4.  drain the queue. Mark each queued allocation once and reach every node its final properties name,
     using the codec of each property's last writer. Include references to nodes without buffered allocations.
R5.  pending = whole live creation records added by s whose nodes are unmarked or whose edges are unkept
R6.  ask each creator to select its pending records against outside node allocations, node roots and reached IDs
R7.  if selection is nonempty, reach each selected node. Require the creator’s enumeration for each selected edge
     and keep it as in R3.
     Return to R4 before testing pending again.
R7a. at the first empty selection, collect the unkept edges added by s that a segment outside s changes
     or deletes. For each edge compare the number of retained segments editing or deleting it with the
     number in s. An absent count means no dependency. If the collection is empty, go to R8.
R7b. for each collected edge use its live image, or for a deleted edge find its allocating segment by ID.
     Fail if absent. Take the structure there and the last write of each property from the addition onward.
     Keep the addition, using the creator for the tag and each last writer for its non-null property.
     Only here follow both endpoints even without the creator’s enumeration. A writer without an enumeration
     contributes no payload references.
R7c. remove those edges from pending. Repeat R4–R7 on the same closure until selection is empty.
R8.  dropped = allocations added by s outside marked and kept
R9.  fail when a segment outside s changes or deletes a dropped allocation, ends an edge at a dropped node,
     or writes a property, edge type or metadata value that its enumeration says names a dropped node
R10. capture the touched entities before pruning with DiscardAudit
R11. in s keep only additions of marked nodes and kept edges and the writes to them in original order.
     Remove all entity deletions and all changes to entities allocated outside s, including parent and stored entities,
     except the owner set writes on a node that a kept edge has as an endpoint.
R12. for each submitted buffer whose subtree keeps a node or edge, retain metadata in every segment of that
     subtree except writes naming a dropped node. Drop all other metadata in s.
     Refresh original-write memberships for the surviving writes.
R13. release each buffer whose subtree keeps no write, children first. After marking the releases,
     compact each affected parent's committed children once in place, preserving survivor order.
     Prune empty segments from s.
R14. refresh point entries and held projections. Compare the touched entities before and after with DiscardAudit.
     Announce one RevertNotice and return the released buffers.
```

### Invariants

- The selector receives the entire current retained set, including reached committed identities, allocations retained outside the superseded subset and those retained by the current closure. A root or typed reference already in the base, including a previously published allocation, enters this set without an allocation traversal.
- The creator’s `ReferenceEnumeration.isRequiredContent` selects whole records. A creator without enumeration selects nothing. Storage records no schema tag.
- A dropped allocation is reported removed and a retained one is never reported removed.
- Each surviving final property is enumerated through the codec of the buffer that last wrote that property, including an equal-value overwrite; deleted properties are not enumerated. Creation selection and structural edge references retain the allocation or edge creator's codec. Outside dependency checks still inspect original writes before any retirement changes a buffer.

### Termination

Each nonempty selection retains at least one more live creation record. A marked allocation expands once and emits finitely many references. The queue therefore empties before every selection. Even a drain that grows only the set of reached committed identities precedes a fresh selection. R7a runs once because outside writes are fixed and the kept set only grows. R7c consumes the remaining candidates under the same bound.

### Complexity

Let W count superseded buffers, segments and writes, Q the explicit roots, V the visits to records across all rounds, outside checks, refresh and release, and U the references and endpoints emitted, including dirty captures. Let I count the total size of constructed images, including whole candidate records, payload snapshots, before and after projections and notices. Let X charge selector work, comparisons, codec processing, ordered navigation, sorting and collection movement beyond these visits.

Time is O(W + Q + V + U + I + X) with expected constant hash access. Auxiliary space is O(W + Q + V + U + I + A), where A is peak additional workspace of selectors, codecs and collection operations. The subset, pending and selected records, released buffers and audit sets fit in the visited records and images. The queue and identity sets include repeated emissions and committed IDs. A selector that materializes outside allocations pays for their enumeration in V and its copy in A. For C child slots across parents losing children, stable compaction costs O(C) time and uses one parent set of at most W entries.

For E unkept additions of edges at R7a, T segments in s and M1 of those edges with a global edit count, the lookup costs expected O(E + M1 × T) time and O(E) space. Only a hit causes further image reads, reference traversal and selection rounds. With indexed roots, a query for an outside node name can scan T segments. After R7b, a chain of n edges whose selector admits one more edge per round can require n rounds testing Θ(n²) candidates in total. With Θ(n) segments and a scan per test, this costs Θ(n³) time.

---

## Algorithm H: Publish a Group

### Problem

**Input:** A group of held buffers, the underlying storage and the merge laws of the node properties, edge properties and metadata names.
**Output:** The storage holds the group's writes as one normalized segment, bound in one pass, and the group is COMMITTED. One notice follows.
**Correctness condition:** Admission and application share one storage critical section. A failed check leaves buffers, logical ID bindings, storage and metadata unchanged and sends no notice. Outside families identify required fixed content through caller-supplied reference enumeration. An otherwise admissible equal write or semantic overwrite may proceed. The default merge law alone does not declare content fixed.

### Steps

<a id="exact-admission"></a>

```
H1.  fail when a buffer of the group is not held (IllegalStateException) or the group is empty (IllegalArgumentException)
H2.  fam = the segments of the group's buffers and their committed children
H3.  nodes, edges = the allocations of fam that are still alive, with their final images
H4.  initialize removals with the node and edge IDs fam deletes without allocating, keeping the kinds separate.
     An addition cancelled within fam contributes no removal. For each nonallocated entity fam changes and each key:
         per writer, keep change(before, after): before is the value the view showed at the writer's first write of
         the key (the stored value when the writer was held, the value a publication replaced after that write, or,
         for a node another held buffer added, that buffer's value), after the value of its last write; an entity
         fam deletes loses its changes
H5.  per metadata name, the same: change(before, after) per writer
H6.  every node a written record names (a property value, an edge type, an edge endpoint, a metadata value),
     read through the enumeration of the buffer that wrote it, is in nodes or stored and not deleted by fam,
     else fail (IllegalStateException)
H7.  every entity H4 changes or fam deletes is stored, or allocated by fam, else fail
H7a. when exact adjacency is configured, check each touched (source, kind, key) against stored memberships.
     Fold presence per edge within each original root using chronological effects for submitting roots
     and supplied visibility for outside roots. Include submitted stored deletions hidden from supplied reads.
     Reject conflicting surviving targets. One root cannot cancel another root’s addition.
H8.  coalesce added edges of one triple into the first stored match if that match is outside removals,
     otherwise into the first addition. Retire the other added IDs as touched and never bound.
     These duplicate IDs do not enter removals.
H9.  each changed key, each coalesced property and each metadata name merges its writers' changes with the stored
     value under the law of its name (equal-or-fail without a declared law); a failed merge raises
     MergeConflictException. Add a metadata name to removals only for a merged null that changes storage.
     Removing an individual property does not remove its entity.
H10. fail if an outside segment changes or deletes an entity in removals, has an edge at a removed node,
     names a removed node through its writing buffer's enumeration or writes a removed metadata name.
     Also refuse any deletion or unequal update of a stored record required by an outside family.
     For ordinary replay, omit outside inspection if the segment removes no entity or metadata name
     and changes no stored record to a different value. Presence and payload checks still apply.
H11. segment = nodes, then node changes, then edges, then edge changes, edge deletions, node deletions, metadata
H12. apply the segment; bind each added entity to its stored ID; drop the group's held records; set the group COMMITTED
H13. announce one notice: the nodes and edges the group added, changed, deleted or merged, classified by the
     before/after classifier of DiscardAudit
```

### Invariants

- H1–H10 validate the plan before H11–H13 apply it. Reference or outside-family refusal raises `IllegalStateException`.
- A logical ID of an added entity stays its ID after H12; a retired duplicate ID is reported removed and its stored edge restored.
- A writer's before-image is the value visible at its first write to that key. Its after-image is the value after its final write. The merge law resolves differences between writers independently of publication order.
- The outermost buffer remains the merge writer for its family's changes and before-images. Each final allocation property, stored node or edge edit and metadata change is enumerated through the buffer of its last write; an equal overwrite replaces that enumeration, and null after-values ask no codec question.
- The shared outside-family inspection forms each family's complete selector set from its original segments' typed payload references and attached nodes, using each writing buffer's codec. It reads that set as membership in the original-write index, whose references each writing codec emitted at the index flush, and reuses each segment's membership for removal safety and selection without enumerating its payload; segmentation does not reset that set. Every distinct writing codec selects over the whole candidate record and family set, with no runtime prerequisite on the candidate's identity or endpoints. Held families and an open family's chronological suffix follow the same rule.

### Termination

Every step is a finite pass over the group's records, the entities they name, or the existing outside-family records and effect comparisons required by admission.

### Complexity

Let S count group buffers, segments and writes, R emitted group references, M stored matches inspected for coalescing, V registry, outside-record, pinning and maintenance visits and Uo outside references inspected. Let I count the total size of images and copies, including whole records, before-images, property snapshots, merged content, projections and notices. Let X charge additional codec, merge, comparison, selector, storage and collection work, including sorting. For s ordinary replay segments with a removal or unequal stored change and T original outside segments, admission tests at most s × T outside-segment predicates. Charge the actual visits in V.

With expected constant hash access, time is O(S + R + M + V + Uo + I + X) plus configured admission time. Auxiliary space is O(S + R + M + V + Uo + I + A) plus configured admission space. A is peak additional workspace of codecs, selectors, merge laws and collection operations. These bounds include writer changes and contributors, triple groups, reference and removal sets, outside-family selections, the normalized segment and both audit images. Charge materialized keys and payloads by size in I.

---

## Edge Cases

- An added edge coalesces with the first stored match only when that match survives H4. A retired duplicate has no stored binding.
- A node a group adds and another group's record names is an unresolved reference to the second group until the first publishes; the second group fails at H6 and nothing changes.
- Two groups that set one key to different values with no declared law fail at H9 on the second publication; nothing changes.
