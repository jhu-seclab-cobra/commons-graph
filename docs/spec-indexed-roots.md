# Indexed roots

Declarations: [indexed roots design](design-indexed-roots.md). The class reads and writes the metadata of one `IStorage`.

## Add a root

### Problem

Give each root of a storage a number that no other root of the storage has, and make the root ID and the path of that number readable after the storage is reopened, so that a numbering continues where it stopped.

### Steps

1. Enter the critical section of the storage.
2. Take the next count of the counter (see [Next count](spec-metadata-counters.md#next-count)); the number is the count minus one. The counter writes the new count to its entry as an `IntVal`.
3. Write the entry of the number in the ID prefix with the root ID as a `StrVal`.
4. Write the entry of the number in the path prefix with the path as a `StrVal`.
5. Leave the section and return the number.

### Invariants

- The counter is opened when the object is made, from the stored value of its entry (0 when absent); the first number of an empty storage is 0.
- After a call the counter entry equals the number plus one, the ID entry of the number is the root ID, and the path entry of the number is the path.
- Use one live allocator per counter key. Two instances opened before either writes can both issue zero.
- Each call is one critical section, three `setMeta` calls and no `getMeta` after construction.

### Termination

No loop; each call does a bounded number of steps.

### Complexity

O(1) time per call, with no allocation beyond the stored values.

## Lookups

### Problem

Answer the root ID or the path of a number and the number of a path from the stored entries alone.

### Steps

1. Build the entry name: the prefix of the lookup followed by the number or the path.
2. Read the entry with one `getMeta`.
3. Return its core when the value has the stored kind (`StrVal` for the ID and the path, `IntVal` for the number); otherwise return null.

### Invariants

- A lookup reads one entry and holds no index in memory, so it sees every write of the storage, including one by another object over the same storage.
- A number recorded by `setNumber` is the last number written for that path.

### Termination

No loop.

### Complexity

Each lookup or reverse mapping write uses one metadata operation plus construction and hashing of the prefixed key.
