# Write Buffer Scope and Supplier Observation Design

Algorithm: [Buffer scope and supplier observation specification](spec-storage-buffer-scope.md). Storage contracts: [Storage design](design-storage.md).

## Design Overview

- **Functions:** Public inline `InterpretationStorage.withBuffer` in `WriteBufferScope.kt` and public inline `Supplied<T>.observed` in `SuppliedObservation.kt` (`edu.jhu.cobra.commons.graph.storage`).
- **Relationships:** `withBuffer` delegates buffer lifecycle and state transitions to `InterpretationStorage.openBuffer`, `WriteBuffer.commit` and `WriteBuffer.discard` on `BufferStack`. `observed` consumes a `Supplied<T>` produced by `SuppliedReads` or `SuppliedEdgeReads` and passes `Supplied.suppliers` to a caller-supplied observer.
- **Abstract:** None; the result type `R` / value type `T`, the completion predicate `completed`, and the observer `observe` are type and function parameters.
- **Exceptions:** None of their own; `withBuffer` propagates any exception from `body`, `completed`, `commit` or `discard` after discarding any still-open buffer once, and `observed` propagates any exception from `observe`.
- **Dependency roles:** Helper extensions over `InterpretationStorage`, `WriteBuffer`, and `Supplied`. Neither carries any domain type, result type, ownership rule, or publication policy.

## Function Specifications

### `InterpretationStorage.withBuffer(completed, body)`

- **Visibility:** Public inline extension function on `InterpretationStorage`.
- **Responsibility:** Run `body` inside a fresh nested write buffer, commit that buffer when `completed` accepts the result, discard it otherwise, and return the result.
- **Inputs:**
  - `completed: (R) -> Boolean` — predicate evaluated once on the result of `body`.
  - `body: () -> R` — computation whose writes target the opened buffer.
- **Buffer-state guarantee:** Opens one buffer via `openBuffer()` before `body`. When `body` returns normally and `completed(result)` is true, commits the buffer; otherwise discards it. When `body`, `completed`, `commit` or `discard` throws while the buffer is still `WriteBuffer.State.OPEN`, discards the buffer once before propagating the exception. On return or unwind, the opened buffer is closed exactly once and the innermost open buffer on `InterpretationStorage` is restored to the enclosing buffer (or none).
- **Cost:** Opens one buffer and closes it once per call; being `inline`, it allocates no function object for `completed` or `body`.

### `Supplied<T>.observed(observe)`

- **Visibility:** Public inline extension function on `Supplied<T>`.
- **Responsibility:** Deliver `Supplied.suppliers` to `observe` and return `Supplied.value`.
- **Inputs:**
  - `observe: (Set<WriteBuffer>) -> Unit` — observer receiving the `suppliers` set of the `Supplied<T>` receiver.
- **Buffer-state guarantee:** Opens, commits, holds, publishes and discards no buffer; leaves every buffer in the stack and every supplier buffer's `WriteBuffer.state` unchanged unless `observe` itself mutates a buffer.
- **Cost:** Zero allocations; `inline` passes `suppliers` directly to `observe` and returns `value`.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.InterpretationStorage
import edu.jhu.cobra.commons.graph.storage.Supplied
import edu.jhu.cobra.commons.graph.storage.WriteBuffer
import edu.jhu.cobra.commons.graph.storage.observed
import edu.jhu.cobra.commons.graph.storage.withBuffer

fun recordIfNonNull(storage: InterpretationStorage, compute: () -> String?): String? =
    storage.withBuffer(completed = { it != null }) {
        compute()
    }

fun <T> readAndRecord(read: Supplied<T>, onSuppliers: (Set<WriteBuffer>) -> Unit): T =
    read.observed(onSuppliers)
```
