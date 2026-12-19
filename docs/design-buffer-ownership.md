# Buffer Ownership Design

Algorithm: [Buffer ownership specification](spec-buffer-ownership.md). Storage contracts: [Storage design](design-storage.md). Scoped buffer execution: [Buffer scope design](design-storage-buffer-scope.md).

## Design Overview

- **Types:** `BufferRuns<O, T>` and `BufferRun<O, T>` (`BufferRuns.kt`, `BufferRun.kt`), `PublicationGuard` (`PublicationGuard.kt`) and the extension `InterpretationStorage.retireWithRoots` (`RetireWithRoots.kt`), in `edu.jhu.cobra.commons.graph.storage`.
- **Relationships:** `BufferRuns` opens every run with `InterpretationStorage.openBuffer()`, commits and discards through `WriteBuffer`, and retires through `retireWithRoots`, which calls `InterpretationStorage.retirementRoots` and `InterpretationStorage.retire` once each. It reads no property of any buffer or node.
- **Abstract:** None. The owner handle type `O` and the tag type `T` are type parameters.
- **Exceptions:** `BufferRuns` throws `IllegalStateException` only when a run is ended with none open. Every other exception comes from the body or from the storage and propagates unchanged.
- **Dependency roles:** A scope over one `InterpretationStorage`. It carries no domain type, no stop rule and no retirement roots of its own: the caller supplies the owner handles, the tags and, for a retirement it makes itself, the roots.

## State of the Scope

The scope owns four pieces of state: the open run (the buffer that receives writes now), the writer (the owner whose runs are being written; null while the body writes), the list of body runs of the running traversal (returned by `startBody`) and the list of committed runs a retirement may still drop (`runs`). A caller keeps what belongs to its own rule: the outer buffer the runs nest in, the token that tells which scope created an owner handle, the roots of its final retirement, the test of which owners a traversal used, and the decision to keep or discard a side run.

## Type Specifications

### `BufferRuns<O, T>(storage)`

- **`startBody(): List<WriteBuffer>`:** Sets the writer to null, opens the first run and returns a new list that collects the buffers of the body runs in the order they open.
- **`endRun()`:** Commits the open run.
- **`nested(owner, body)`:** Ends the invoker's run, runs `body` with `owner` as writer, and on return or throw restores the invoker as writer with a new run. On a throw it first discards the open run and retires the other runs of `owner` with no explicit root (spec: Nested Owner).
- **`openSide()`, `keepSide(tag)`, `discardSide()`:** A buffer outside every owner: kept in `runs` with a tag, or discarded.
- **`keep(buffer)`:** Records a committed buffer an earlier retirement kept, with no owner and no tag.
- **`discardOpen()`:** Discards the open run when the caller abandons the scope.
- **`runs`:** The committed runs a retirement may still drop, in the order they were opened or kept. The list is live: a caller that filters it for its own retirement copies what it needs first.
- **Cost:** One `openBuffer()` per run, one `retireWithRoots` call per throwing owner that has other runs, no copy of `runs`, and a scan of the runs added since the owner started, only on a throw.

### `BufferRun<O, T>`

- A committed buffer with its `owner` (null for a run no nested owner wrote) and its `tag` (null unless `keepSide` recorded one).

### `InterpretationStorage.retireWithRoots(dropped, explicit, edges)`

- Retires `dropped` with `retirementRoots(dropped, explicit, edges)` and returns the buffers of `dropped` the retirement did not release, in the order of `dropped`.

### `PublicationGuard`

- **`canDiscard`:** Whether the caller may discard the buffer that publishes; true until a publication starts. An `open` class: a caller's own session type extends it and reads or sets `canDiscard` directly.
- **`publish(isUnapplied, publish)`:** `inline`. Sets `canDiscard` false, calls `publish`, and when `publish` throws `MergeConflictException` sets `canDiscard` to `isUnapplied()` and rethrows. Any other throw leaves `canDiscard` false and does not call `isUnapplied`. The caller decides what `isUnapplied` reads (spec: Publication Guard).
- **Cost:** One assignment before the call, and one `isUnapplied` call per conflict.

## Caller Example

```kotlin
class Handle(val token: Any)

val token = Any()
val scope = BufferRuns<Handle, String>(storage)
val body = scope.startBody()
val handle = Handle(token)
scope.nested(handle) { /* writes of the nested owner */ }
scope.endRun()
val used = setOf(handle)
val unused = scope.runs.filterNot { it.owner in used }.map { it.buffer }
if (unused.isNotEmpty()) storage.retireWithRoots(unused, roots)
```
