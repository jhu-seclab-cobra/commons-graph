# Storage concurrency

## Design Overview

- **Types:** `IStorage`, `Lock`; the extension `criticalSection` coordinates compound calls.
- **Relationships:** Every concurrent implementation exposes its own write lock; callers and graph implementations use that same lock.
- **Exceptions:** No synchronization-specific exception; exceptions from the action propagate after lock release.
- **Dependency roles:** `IStorage` owns the lock; callers supply actions.

## Class / Type Specifications

### Storage critical section

**Responsibility:** `IStorage.criticalSection(action)` runs `action` holding the storage's `criticalSectionLock`, or runs it unguarded when that is `null`. A thread-safe `IStorage` makes individual calls atomic. Enclose compound reads and writes in `criticalSection` when they must be atomic together. For lazy queries, include both construction and iteration. Keep the Label hierarchy stable during traversal. A nested call on a thread that already holds the lock runs under that hold and takes no further one: the hold excludes every other thread until the outermost holder exits.

Each concurrent implementation coordinates single calls and compound operations through one synchronization domain. Read and write holds can be distinct. Single-threaded implementations run unguarded.

A caller holding a storage's read lock never enters its critical section (a read lock does not upgrade to the write lock). Storage implementations never invoke caller code while holding their read lock.

**Concurrent use per implementation:**

| Implementation | Thread-safe | Returned collections (property maps, adjacency sets, ID and meta-name sets) |
|----------------|-------------|-------------------------------------------|
| `NativeStorageImpl`, `JgraphtStorageImpl`, `MapDBStorageImpl`, `Neo4jStorageImpl` | No (`criticalSectionLock` is `null`) | -- |
| `NativeConcurStorageImpl`, `JgraphtConcurStorageImpl`, `MapDBConcurStorageImpl`, `Neo4jConcurStorageImpl`, `LayeredStorageImpl` | Yes | Copies, readable outside the lock |

A section that holds two storages' locks at once (a `criticalSection` nested inside another storage's, or `transferTo`, which keeps the source locked while writing the target) deadlocks against a thread taking the same two locks in the opposite order. Callers take the locks of any two storages in one fixed order.

Code: `storage/StorageCriticalSection.kt`

## Function Specifications

`IStorage.criticalSection(action: () -> T): T` invokes a synchronous action once and returns its result; a non-null criticalSectionLock is held for the full invocation and released on every exit, a `StackOverflowError` included. With a null lock, the action runs unguarded.

## Exception / Error Types

Action exceptions propagate. A `StackOverflowError` propagates too, and its exit releases the lock: before it takes the lock, a section checks that the stack at its own frame has room for the release and throws the overflow when it has not, so no hold is left; its exit then releases the lock down to the holds the thread had on entry, which also frees a hold that a storage call of the action left when the overflow cut that call's own release. A section entered by a thread that already holds the lock takes no hold and makes no stack check, since it has no hold of its own to release, and runs only the checks the lock applies after an acquisition; a section that took the lock made the check at its own frame, and its exit releases every hold the sections nested in it left. The lock of a storage that does not count the holds of a thread (any `Lock` other than a reentrant lock) is taken by every section and released once. A caller never suspends or waits on another thread while holding the section, and never attempts to upgrade a held read lock to a write lock.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.NativeConcurStorageImpl
import edu.jhu.cobra.commons.graph.storage.criticalSection

val storage = NativeConcurStorageImpl()
val count = storage.criticalSection {
    storage.addNode()
    storage.nodeIDs.size
}
check(count == 1)
```

## Open Gaps

- **A single storage call outside a critical section can lose its own unlock.** The [release obligation](spec-storage.md#lock-release) covers individual calls. A section that takes the lock checks its stack headroom, every section releases down to its entry holds, and every other lock use takes the storage's own lock with `withLock` or with `read` and `write` and releases it in a `finally`, in `NativeConcurStorageImpl`, `LayeredStorageImpl`, `StorageAccessGuard` (guarded reads and `close`), `JgraphtConcurStorageImpl`, `MapDBConcurStorageImpl` and `Neo4jConcurStorageImpl`. A `StackOverflowError` thrown inside the unlock of such a call outside any section leaves the lock held by that thread. A caller observes the error, and then every other thread that calls the storage, and `close`, waits without end.
- **A read hold left by a read-only call is not released by a section exit.** The [release obligation](spec-storage.md#lock-release) covers read holds too. The exit of `criticalSection` counts and releases only the holds on the write lock. A storage call that takes a separate read hold (for example `NativeConcurStorageImpl.containsNode`) whose unlock was cut by a `StackOverflowError` leaves a hold on the read lock, and the section exit does not release it. A caller observes that a later write acquisition on that thread (a write call or a `criticalSection`) blocks without end, because a read lock does not upgrade to the write lock.
