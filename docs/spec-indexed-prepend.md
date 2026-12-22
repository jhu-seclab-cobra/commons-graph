# Indexed Prepend Algorithm

Types and operations: [Indexed prepend design](design-indexed-prepend.md). One insert is at most one write and one read.

## Add One Entry

### Problem

Given an edge `e`, a registered list property `p`, an entry `x` and the caller's index `I` that holds the entries of the
list the caller read, add `x` to the stored list once and leave `I` following the value the storage holds.

### Precondition

The caller holds the storage critical section, has read the list `s` that `prepended` extends, and has told whether
`I` holds `x`.

### Steps

1. If `I` holds `x`, return false.
2. Let `n` be the list from `prepended()`, the list `s` with `x` added.
3. Write `n` to `p` of `e` with one `setEdgeContents` call.
4. Read `p` of `e` in the ACTIVE layer once; fail unless it returns a value `h`.
5. Call `record(h)`, so that `I` follows `h`, and return true.

### Invariants

- `I` is recorded against `h`, never against `n`; the two are the same value unless the storage changed it.
- A recorded entry causes no call of `prepended`, no write and no read.
- The order is write, read, record; a failure of step 3 or 4 leaves `I` unchanged.

### Termination

Each step is one call.

### Complexity

An existing entry skips preparation, write and read. An insertion performs each once.

### Edge cases

- The storage keeps `n` as written: `h` is `n`.
- The storage holds another value: `I` follows that value.
- No value after the write: step 4 fails, the write stays, and `I` is unchanged.
