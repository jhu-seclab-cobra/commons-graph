# Revert-Aware Result Cache Algorithm

Types: [Revert-aware result cache design](design-storage-revert-cache.md). Revert notification: [Revert](spec-storage.md#steps--revert-clearactivelayer).

## Cached Read

### Problem

Given a loader that reads the result of a key from a storage, and a caller that marks when a run completes and when a new run begins, return for each key the result the loader gives at the time of the read, calling the loader as seldom as the following allows: after the run completed, a key is loaded at most once until the next restart or revert. Correct when no read returns a result kept from before a restart, a revert, or a run that had not completed, and a read before completion or over a non-revertible storage always loads.

### Precondition

Calls to `get`, `restart` and `complete` come from one thread at a time, and a revert of the storage does not run concurrently with them. The loader does not call `get`, `restart` or `complete` of the same cache.

### Steps

State: `completed = false`, an empty map `kept`, and `revertible` = whether the storage is an `IRevertibleStorage`.

1. Construction: when `revertible`, register a revert listener whose action is step 4.
2. `get(key)`:
   a. If `completed`, return `kept[key]` when present; otherwise load `key`, store the result in `kept` and return it.
   b. Otherwise return the load of `key` and store nothing.
3. `complete()`: set `completed` to `revertible`.
4. `restart()`, also run by each revert notification: set `completed` to false and empty `kept`.

### Invariants

- `kept` is empty while `completed` is false.
- `completed` is true only when `revertible` is true.
- Every entry of `kept` was loaded after the last `complete`, and no restart or revert has happened since.
- A hit calls the loader zero times; a miss or a read before completion calls it once.

### Termination

Each operation performs a bounded number of map operations and at most one loader call.

### Complexity

Let `k` be the number of kept keys. `get` costs one map lookup, plus one loader call and one map insertion on a miss. `complete` costs O(1). `restart` costs O(k) to empty the map, once per run and once per revert. Space is O(k) and zero before completion.

### Edge cases

- A revert that changes nothing still notifies, so it also clears the cache.
- A loader exception on a miss stores nothing for that key.
- `restart` before any `complete` changes no observable behavior.
