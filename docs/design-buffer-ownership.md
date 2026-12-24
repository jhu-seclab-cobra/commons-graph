# Buffer Ownership Design

Algorithm: [Buffer ownership specification](spec-buffer-ownership.md). Storage contracts: [Storage design](design-storage.md). Scoped buffer execution: [Buffer scope design](design-storage-buffer-scope.md).

## Design Overview

- **Types:** `BufferRuns<O, T>` and `BufferRun<O, T>` (`BufferRuns.kt`, `BufferRun.kt`), `PublicationGuard` (`PublicationGuard.kt`) and the extension `InterpretationStorage.retireWithRoots` (`RetireWithRoots.kt`), in `edu.jhu.cobra.commons.graph.storage`.
- **Relationships:** `BufferRuns` opens every run with `InterpretationStorage.openBuffer()`, commits and discards through `WriteBuffer`, and retires through `retireWithRoots`, which calls `InterpretationStorage.retirementRoots` and `InterpretationStorage.retire` once each. For a [side run](spec-buffer-ownership.md#side-run) it calls `InterpretationStorage.nodeSupplier` once with the returned Node’s `storageId`.
- **Abstract:** None. The owner handle type `O` and the tag type `T` are type parameters.
- **Exceptions:** `BufferRuns` throws `IllegalStateException` when a run is ended with none open or a side run starts with a run open. Exceptions from the body, the tag function and Storage propagate unchanged.
- **Dependency roles:** A scope over one `InterpretationStorage`. It carries no domain type, no stop rule and no retirement roots of its own: the caller supplies the owner handles, the tags and, for a retirement it makes itself, the roots.

## State of the Scope

The scope owns four pieces of state: the open run (the buffer that receives writes now), the writer (the owner whose runs are being written; null while the body writes), the list of body runs of the running traversal (returned by `startBody`) and the live list `runs`, which includes nested runs as soon as they open. The caller supplies the outer buffer the runs nest in, the token that tells which scope created an owner handle, the roots of its final retirement, the test of which owners a traversal used and the tag for a kept side run.

## Type Specifications

### `BufferRuns<O, T>(storage)`

- **`startBody(): List<WriteBuffer>`:** Sets the writer to null, opens the first run and returns a new list that collects the buffers of the body runs in the order they open.
- **`endRun()`:** Commits the open run.
- **`nested(owner, body)`:** Ends the invoker's run, runs `body` with `owner` as writer, and on return or throw restores the invoker as writer with a new run. On a throw it first discards the open run and retires the other runs of `owner` with no explicit root (spec: Nested Owner).
- **`keepSideIfSupplied(tag, body)`** returns the Node produced by `body` and keeps the side buffer in `runs` with no owner and `tag(node)` only if the buffer allocated that Node.
- **`keep(buffer)`:** Records a committed buffer an earlier retirement kept, with no owner and no tag.
- **`discardOpen()`:** Discards the open run when the caller abandons the scope.
- **`runs`:** The live list includes a nested run as soon as it opens. It also includes kept buffers and committed side runs in insertion order.
- **Cost:** One `openBuffer()` per run, one `retireWithRoots` call per throwing owner that has other runs, no copy of `runs`, and a scan of the runs added since the owner started, only on a throw.

Code: `storage/BufferRuns.kt`

### `BufferRun<O, T>`

- A committed buffer with its `owner` (null for a run no nested owner wrote) and its `tag` (null unless `keepSideIfSupplied` recorded one).

Code: `storage/BufferRun.kt`

### `InterpretationStorage.retireWithRoots(dropped, explicit, edges)`

- Retires `dropped` with `retirementRoots(dropped, explicit, edges)` and returns the buffers of `dropped` the retirement did not release, in the order of `dropped`.

Code: `storage/RetireWithRoots.kt`

### `PublicationGuard`

- **`canDiscard`:** Whether the caller may discard the buffer that publishes; true until a publication starts. An `open` class: a caller's own session type extends it and reads or sets `canDiscard` directly.
- **`publish(isUnapplied, publish)`:** `inline`. Sets `canDiscard` false, calls `publish`, and when `publish` throws `MergeConflictException` sets `canDiscard` to `isUnapplied()` and rethrows. Any other throw leaves `canDiscard` false and does not call `isUnapplied`. The caller decides what `isUnapplied` reads (spec: Publication Guard).
- **Cost:** One assignment before the call, and one `isUnapplied` call per conflict.

Code: `storage/PublicationGuard.kt`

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
val node = scope.keepSideIfSupplied(tag = { it.id }) { graph.addNode("result") }
val unused = scope.runs.filterNot { it.owner in used || it.tag == node.id }.map { it.buffer }
if (unused.isNotEmpty()) storage.retireWithRoots(unused, roots)
```
