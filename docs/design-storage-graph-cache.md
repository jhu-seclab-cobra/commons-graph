# Graph Cache Directory Design

Algorithm: [Graph cache directory](spec-storage-graph-cache.md). Export format: [Storage export and import](design-storage.md#storage-exportimport).

## Design Overview

- **Classes**: `GraphCacheDirectory` (public object in `storage/nio/`)
- **Relationships**: `GraphCacheDirectory` calls `NativeCsvIOImpl.export` to write a stage; the caller supplies the cache path, the storage and an optional step that adds files
- **Abstract**: none
- **Exceptions**: `InterruptedException` and `IOException`; no type of its own
- **Dependency roles**: Helper: `GraphCacheDirectory` owns the lock file, the stage and the previous directory beside a cache directory. The caller owns what the cache directory means: its path, its identity, the format version and the extra files.

A caller keeps one exported graph per cache directory and replaces it whole. Readers and writers in several threads or processes of one machine share the directory through its lock. The declaration carries no language name, no cache key and no file name of the caller.

## Class / Type Specifications

### GraphCacheDirectory

**Responsibility:** Locks a cache directory, exports a storage to a stage next to it, and replaces the cache directory by the stage so that a reader under the lock sees either the old export or the new one.

**State:** none. The lock lives in the file system and in the lock channel of one call; no registry of locks stays in memory.

Code: `storage/nio/GraphCacheDirectory.kt`

**Sibling names:** for a cache directory `<parent>/<name>`:

| Sibling | Name | Lifetime |
|---------|------|----------|
| Lock file | `.<name>.lock` | created on first lock, never removed |
| Previous directory | `.<name>.previous` | exists between the two moves of a publication, or after an interrupted one |
| Stage | `.<name>-<unique>` | exists from the start of an export until it ends |

## Function Specifications

| Function | Behavior | Input | Output | Errors |
|----------|----------|-------|--------|--------|
| `withLock` | Runs an action under the exclusive lock of the cache directory, after recovering a previous directory. | `cache: Path`, `action: () -> T` | the action's result | `InterruptedException` while waiting; `IOException` |
| `exportStaged` | Exports a storage to a stage, runs the caller step on the stage, then publishes the stage under the lock and removes the stage on every exit. | `cache: Path`, `storage: IStorage`, `addFiles: (stage: Path) -> Unit` (default: none) | -- | `InterruptedException`; `IOException`; the step's own |
| `publish` | Installs the stage under the caller’s lock. An existing cache first moves to the previous directory. | `stage: Path`, `cache: Path` | -- | `IOException` |

`withLock` returns once the action returns; the channel closes on every exit. A thread that waits retries every 10 ms and throws `InterruptedException` when interrupted, so one lock call never blocks an interrupted thread.

`exportStaged` exports the stage and runs `addFiles` before acquiring the lock. The lock covers recovery, publication and recursive cleanup of the previous directory. The step receives the stage path and may write any file there; a file it writes is part of the published cache directory. A failure of the export or the step, and an interruption before publication, leave the previous cache directory unchanged.

`publish` is public so that a caller that already holds the lock, or a test, can run the replacement alone. Without the lock, two publications of one cache directory can interleave.

## Exception / Error Types

- `InterruptedException`: the thread is interrupted while it waits for the lock, or its interrupt flag is set after the export and before publication.
- `IOException`: a file system operation fails, or a directory cannot be removed. When the second move of `publish` fails, the previous directory is restored first and the failure then propagates.
- An `addFiles` exception propagates when cleanup succeeds. Failure to remove the stage throws `IOException` from `finally`.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.graph.storage.nio.GraphCacheDirectory
import edu.jhu.cobra.commons.graph.storage.nio.NativeCsvIOImpl
import java.nio.file.Path
import kotlin.io.path.writeText

val cache = Path.of("workspace", "graph")
val storage = NativeStorageImpl()

GraphCacheDirectory.exportStaged(cache, storage) { stage -> stage.resolve("notes.txt").writeText("complete") }

val ready = GraphCacheDirectory.withLock(cache) { NativeCsvIOImpl.isValidFile(cache) }
```

## Open Gaps

- Does a cache directory on a file system without atomic moves need a fallback? `publish` requires atomic moves and fails with `IOException` otherwise; no consumer asks for more.
