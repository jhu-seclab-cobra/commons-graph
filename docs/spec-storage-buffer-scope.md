# Write Buffer Scope and Supplier Observation Specification

Declarations: [Buffer scope and supplier observation design](design-storage-buffer-scope.md).

## Scoped Buffer Execution

### Problem

Given an `InterpretationStorage`, a completion predicate `completed: (R) -> Boolean`, and a computation `body: () -> R`, run `body` with its writes isolated in one write buffer so that writes survive if and only if `body` returns a result accepted by `completed`, and no open buffer leaks on any exit.

### Precondition

Calls obey `InterpretationStorage`'s single-writer thread discipline.

### Steps

1. Call `openBuffer()` to obtain a `WriteBuffer` nested inside any currently open buffer; set `committed = false`.
2. Execute `result = body()` inside a `try` block.
3. Evaluate `completed(result)`. If true, call `buffer.commit()` and set `committed = true`.
4. Return `result`.
5. In `finally`: if `!committed && buffer.state == WriteBuffer.State.OPEN`, call `buffer.discard()`.

### Invariants

- Exactly one `openBuffer()` call occurs per `withBuffer` invocation.
- The opened buffer is closed (`commit()` or `discard()`) at most once: `commit()` is called only when `completed(result)` is true; `discard()` is called in `finally` only when `commit()` did not succeed and the buffer is still `WriteBuffer.State.OPEN`.
- When nested inside an enclosing open buffer, committed writes move to the enclosing buffer and are not published to the underlying storage until that outer buffer commits.

### Termination

Bounded constant number of buffer operations plus one execution of `body` and at most one evaluation of `completed`.

### Complexity

O(1) stack and allocation overhead beyond the single `WriteBuffer` from `openBuffer()` and the work of `body`, `commit`, or `discard`.

### Edge cases

- If `body()` throws or performs a non-local return, `completed` is not called and `finally` discards the buffer once.
- If `completed(result)` throws, `commit()` is not called and `finally` discards the buffer once.
- If `buffer.commit()` throws before transitioning the buffer out of `WriteBuffer.State.OPEN`, `finally` discards the buffer once and propagates the exception.
- If `buffer.discard()` throws, `finally` does not invoke `discard()` a second time because `discard()` is called only in `finally`.

## Supplier Observation

### Problem

Given a `Supplied<T>` holding a read `value` and its contributing `suppliers: Set<WriteBuffer>`, pass `suppliers` to `observe` and return `value` without altering buffer state or allocating.

### Precondition

None beyond a valid `Supplied<T>` instance.

### Steps

1. Call `observe(suppliers)`.
2. Return `value`.

### Invariants

- `observe` receives the exact `suppliers` reference of the receiver once.
- `value` is returned unchanged.
- No buffer is opened, committed, held, published, or discarded by `observed`.

### Termination

One call to `observe` and one return.

### Complexity

O(1) time beyond `observe`; zero allocations.
