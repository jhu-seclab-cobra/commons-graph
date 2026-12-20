# Metadata sequence

Declarations: [metadata sequence design](design-metadata-sequence.md).

## Next text

### Problem

Give each call the text of the next count of one sequence from 0, durable in a metadata entry, so that a reopened storage continues the sequence and no two calls over one object return the same text.

### Steps

1. Enter the critical section of the storage.
2. Take `format(count)`.
3. Set the count to the count plus one with `Math.incrementExact`.
4. Write the count to the entry as an `IntVal`.
5. Leave the section and return the text.

### Invariants

- The count is read from the entry once, when the object is made.
- After a call the entry holds the count after the issued one, so a reopened object issues the next text.
- A lower entry, left by a discarded write, does not lower the count in memory.

### Termination

No loop.

### Complexity

One `format` call, one increment and one `setMeta` per call; O(1) beyond the cost of `format`.

## Saved count

### Problem

Let a caller set the count back to its value at a point after it discards the storage writes made since, together with other counters.

### Steps

1. Read the count inside the critical section and keep it.
2. On close, set the count to the kept value inside the critical section, then close the other `AutoCloseable` when one is given.

### Invariants

- The close changes the count in memory only.
- The kept value is the count at the save, however many texts were issued since.

### Termination

No loop.

### Complexity

O(1) time and space.
