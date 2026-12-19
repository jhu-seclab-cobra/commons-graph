# Cell Publication Algorithm

Types and operations: [Cell publication design](design-cell-publication.md). One publication is at most one write.

## Publish One Cell

### Problem

Given an edge `e`, a family `F`, a cell name `c` and the caller's index, make the cell hold the root the caller
prepares, with the anchor of `F` extended when the cell is new, and leave the index following the root written.

### Precondition

The caller holds the storage critical section. Roots are immutable: a stored root is never changed in place.

### Steps

1. Let `s` be the root of `c` of `e` in the ACTIVE layer, or null when the cell is absent.
2. Let `m = membership(s)` and `u = prepare(s, m)`.
3. If `u` is the instance `s`, return; nothing is written.
4. Let `W` hold `c` with `u`. If `s` is null and `anchor` is given, add the anchor property of `F` with `anchor(a)`,
   where `a` is the members of that anchor in the ACTIVE layer, empty when it is absent.
5. Write `W` with one `setEdgeContents` call.
6. If `s` is null, run `onNewCell`.
7. Call `record(m, u)`.

### Invariants

- A repeated or unchanged input gives `u = s`, so it writes neither the cell nor the anchor.
- The cell and its anchor are in one write, so the stored anchor never lists a cell that is absent or the reverse.
- The anchor is read only for a new cell.
- `record` runs after the write and after `onNewCell`.

### Termination

Each step is one call.

### Complexity

One cell read, one `prepare` call and one write; one more read for a new cell with an anchor. No pass over the cells.

### Edge cases

- An existing cell with a changed root writes the cell alone, with no anchor and no follow-up.
- A new cell with no `anchor` writes the cell alone and still runs `onNewCell`.
- A failure before step 5 leaves the storage and the caller's index as the caller's functions left them.
