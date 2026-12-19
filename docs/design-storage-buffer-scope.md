# Write Buffer Scope Design

Algorithm: [Write buffer scope specification](spec-storage-buffer-scope.md). Storage contracts: [Storage design](design-storage.md).

## Design Overview

- **Functions:** Public inline `InterpretationStorage.withBuffer` in `WriteBufferScope.kt` (`edu.jhu.cobra.commons.graph.storage`).
- **Relationships:** `withBuffer` delegates buffer lifecycle and state transitions to `InterpretationStorage.openBuffer`, `WriteBuffer.commit` and `WriteBuffer.discard` on `BufferStack`.
- **Abstract:** None; the result type `R` is a generic type parameter, and the acceptance predicate `completed` is a caller-supplied lambda.
- **Exceptions:** None of its own; any exception thrown by `body`, `completed`, `commit` or `discard` propagates after ensuring any still-open buffer is discarded once.
- **Dependency roles:** Helper extension over `InterpretationStorage` and `WriteBuffer`. Carries no domain type, result type or hold/publication policy.

## Function Specifications

### `InterpretationStorage.withBuffer(completed, body)`

- **Visibility:** Public inline extension function on `InterpretationStorage`.
- **Responsibility:** Run `body` inside a fresh nested write buffer, commit that buffer when `completed` accepts the result, discard it otherwise, and return the result.
- **Inputs:**
  - `completed: (R) -> Boolean` — predicate evaluated once on the result of `body`.
  - `body: () -> R` — computation whose writes target the opened buffer.
- **Buffer-state guarantee:** Opens one buffer via `openBuffer()` before `body`. When `body` returns normally and `completed(result)` is true, commits the buffer; otherwise discards it. When `body`, `completed`, `commit` or `discard` throws while the buffer is still `WriteBuffer.State.OPEN`, discards the buffer once before propagating the exception. On return or unwind, the opened buffer is closed exactly once and the innermost open buffer on `InterpretationStorage` is restored to the enclosing buffer (or none).
- **Cost:** Opens one buffer and closes it once per call; being `inline`, it allocates no function object for `completed` or `body`.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.InterpretationStorage
import edu.jhu.cobra.commons.graph.storage.withBuffer

fun recordIfNonNull(storage: InterpretationStorage, compute: () -> String?): String? =
    storage.withBuffer(completed = { it != null }) {
        compute()
    }
```
