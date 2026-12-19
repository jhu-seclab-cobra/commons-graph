# Cell Selection Algorithm

Types and operations: [Cell selection design](design-cell-selection.md). A selection is one point read; a complete read
is one row read, one point read per property in ACTIVE, and one pass over the row.

## Select One Cell

### Problem

Given an edge `e`, a layer `L` and a key `k`, return the payload of the cell of `k` or nothing.

### Steps

1. Read the property `nameOf(k)` of `e` in `L` once; return nothing when it is absent.
2. Read its payload `p` as a value of `family`.
3. Fail with `keyMismatch` unless `keyOf(p) = k`; otherwise return `p`.

### Invariants

- One read per selection; the row and the anchor are not read.
- A returned payload records the key that was asked for.

### Complexity

O(1) reads, and one decode of `p`.

### Edge cases

- An absent cell gives nothing, with no failure.

## Take and Check the Cells of One Edge

### Problem

Given an edge `e`, a layer `L`, a reader `read` and an anchor `A`, return the map from each key to `read` of its
payload, whose keys equal `A`, or fail.

### Steps

1. Let `R` be the row of `e` in `L`. When `L` is ACTIVE, drop each property of `R` whose own ACTIVE read returns
   nothing, because the ACTIVE row also lists content an indexed family inherits.
2. For each property `(name, content)` of `R` in order whose name starts with the member prefix of `family`:
   a. Let `p` be the payload of `content` and `k = keyOf(p)`.
   b. Fail with `nameMismatch` unless `name = nameOf(k)`.
   c. Set `M[k] = read(p)`.
3. Compute `A` and fail with `membershipMismatch` unless the keys of `M` equal `A`.

### Invariants

- `M` holds each key at most once, because `nameOf(k)` is one name and `R` holds each name once.
- `A` is read after step 2, so a failure of a cell comes before any read of the anchor.
- Step 1 adds one point read per property of an ACTIVE row and no read in another layer.

### Termination

`R` is finite and each step visits one property.

### Complexity

One row read; in ACTIVE, one point read per property; one decode and one `nameOf` call per cell.

### Edge cases

- A row with no cells gives an empty map, and the anchor must be empty.
- A property of another family or of another kind is skipped, not checked.
