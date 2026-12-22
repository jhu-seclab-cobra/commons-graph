# Graph Cache Directory Algorithm

Types: [Graph cache directory design](design-storage-graph-cache.md). Export: [Storage export and import](spec-storage.md).

## Locked Access

### Problem

Given a cache directory path and an action, run the action while no other thread or process holds the lock of the same cache directory, and make the directory complete before the action reads it. Correct when two actions on one cache directory never overlap, a thread interrupted while it waits stops waiting, and a previous directory left by an interrupted publication never stays beside a cache directory after an action started.

### Precondition

The cache directory and its siblings lie on one file system. Contenders use the same cache path spelling after `toAbsolutePath`.

### Steps

1. Make the parent directory. Open the lock file `.<name>.lock` for writing, creating it.
2. Repeat: when the thread's interrupt flag is set, throw `InterruptedException`; try the file lock without blocking; return the lock on success; when another holder exists in this process or another one, sleep 10 ms.
3. Recover: when the previous directory `.<name>.previous` exists, move it atomically to the cache path if the cache path is absent, and remove it if the cache path exists.
4. Run the action and return its result.
5. Release the lock and close the channel on every exit.

### Invariants

- The lock is held from step 2 to step 5.
- The action starts after step 3.
- The lock file stays.

### Termination

Each retry follows a failed attempt by one sleep; a holder that ends its action releases the lock, and the wait ends when the lock is free or the thread is interrupted.

### Complexity

Per call: one channel, one lock attempt per 10 ms of waiting, at most one move or one recursive removal of the previous directory. The recovery is O(size of the removed directory) and runs only after an interrupted publication.

### Edge cases

- Two threads of one JVM conflict through `OverlappingFileLockException`, which counts as a failed attempt.
- A thread whose flag is already set fails at its first attempt.

## Staged Export

### Problem

Given a cache path, a storage and an optional step that adds files, replace the cache directory by a complete export of the storage plus the step's files. Correct when a reader under the lock sees the old export or the new one, an export failure or interruption before publication leaves the old export unchanged, and no stage remains.

### Steps

1. Make the parent directory and create a unique stage `.<name>-<unique>` there.
2. Export the storage to the stage with the native CSV format.
3. Run the step with the stage path.
4. When the thread's interrupt flag is set, throw `InterruptedException`.
5. Under [Locked Access](#locked-access), run [Publication](#publication).
6. On every exit, remove the stage with its content; an absent stage is a success.

### Invariants

- Steps 1 to 4 run without the lock and never touch the cache directory.
- After successful cleanup in step 6 no `.<name>-<unique>` directory of this call remains.

### Complexity

One export of the storage, one step call and one publication; no copy of the exported files.

### Edge cases

- A failure of step 2 or 3 propagates if cleanup succeeds. A cleanup failure throws `IOException`. The previous cache directory stays in place.
- An interruption during the lock wait propagates if cleanup succeeds.

## Publication

### Problem

Given a stage and a cache path under the lock, make the stage the cache directory by atomic moves, so that a crash between the moves is repaired by the next [Locked Access](#locked-access).

### Steps

1. When the cache directory exists, move it atomically to `.<name>.previous`.
2. Move the stage atomically to the cache path.
3. On every exit of step 2, recover: when the previous directory exists, restore it if the cache path is absent and remove it if the cache path exists.

### Invariants

- After a successful publication the cache directory holds the stage's content and the previous directory is absent.
- After a failed step 2, successful recovery restores the old cache if one existed.
- Only an existing cache produces a previous directory between moves. With no old cache both paths are absent until installation.

### Termination

Publication attempts one or two moves. A failed installation with a previous directory can require a third move to restore it.

### Complexity

Count up to three move attempts and charge recursive cleanup for the visited entries and traversal workspace.

### Edge cases

- With no old cache directory, step 1 moves nothing and a failed step 2 leaves nothing.
- A process that ends between steps 1 and 2 leaves the previous directory; the next locked access restores it.
