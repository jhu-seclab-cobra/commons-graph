# Views during a run of collapses

## Move and append

### Problem

Given selected records in order, a [Label](glossary/glossary-labels.md#label) at its current count and
its parent, report gains in [visibility](model.md#edge-visibility-rule), append one collapse and remember
arrivals for the next collapse. Use the [counted history](spec-label-history.md) before appending its link.

### Steps

1. For each record, read its entries. Compare them once with any saved entries under its ID.
   On a miss, save the entries, visible labels and front labels. A front label is reached at its current
   count and has no cut.
2. Read the origin index. Reuse its view for the same instance and unchanged number of undone steps.
   Otherwise read the stored counts once. From that history retain visible origins absent from storage and
   the sets of front writers per label.
3. Remove the collapsing label from the front. Take its front writers and union them with the writers
   recorded at this count. Skip the record if neither the label nor any writer moves.
4. If the label moves, put its parent on the front and add it to the visible set.
   Add the moving writers to the parent's front writers. For each, test membership in the parent's stored
   origins once. If absent, insert the corresponding origin into the implied set.
5. Report the record once if the visible label or implied origin set grew. Retain every moving record,
   including those with no gain.
6. Append the collapse to the log, even for an empty selection. Unless the parent is the run root,
   add the retained records to its ordered set and increment its arrival count once.
7. When the caller takes arrivals for a label, add its records to the caller's selection, return its count
   (zero if absent) and forget both. Separate collapses may contribute the same record.

### Invariants

- The two views invalidate independently. New index entries are read at the moving count even on a hit.
- All moves see the log before the new link. Only a successful append contributes an arrival.
- The run ends before any discard that would remove a link made by that run.

### Termination

Each finite selection and writer set is consumed once per move. History walks terminate at a cut or absent link.

### Complexity

For r selected records and w writer occurrences in their unions, expected time is O(r + w + 1) plus reads,
entry comparisons, callbacks and [history queries](spec-label-history.md) on misses.
Each origin rebuild decodes once and performs one visible-origin and one front-writer query.
Temporary space is O(r + w) plus query results. Retained space is proportional to the entries and views of
distinct IDs and pending arrivals in this run. Taking a records set of size n costs O(n + 1) expected time.

## Repair a cut

### Problem

On first use of a label, restore a missing parent for a visible cut label without republishing unchanged entries.

### Steps

1. Read the record's entries. Stop if the label is uncut.
2. [Heal the history](spec-label-history.md) and publish the old and new entries only if they differ.

### Invariants

- An absent parent link, invisible child or already visible parent causes no write.

### Termination

At most one finite history query runs per record.

### Complexity

Beyond the read and publication, expected O(1) for an uncut label. A cut costs one heal and one comparison,
with the time and space of that history walk and any updated own entries.

## Read visible origins

### Problem

Return the stored history by identity while no supplied label has collapsed. Otherwise expose the implied
and stored origins in traversal order with counts reset to zero.

### Steps

1. Scan labels until a positive collapse count occurs. Return the original history if the scan ends first.
2. Read the entries and stored counts once. Derive visible origins, associate each with zero and build the result.

### Invariants

- The unchanged case, including an empty set of labels, never reads entries or builds a history.
- Rebuilding preserves the order of first occurrence of each visible origin.

### Termination

The label set and the chains of the stored history are finite.

### Complexity

For n labels tested, s stored origins and c chain entries, expected time is O(1 + n) on a hit and
O(1 + n + s + c) on a rebuild with constant-time log reads and a linear builder. Additional space is
O(1) on a hit and O(1 + s + c) on a rebuild.
