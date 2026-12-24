# Indexed Roots Design

## Design Overview

- **Classes:** `IndexedRoots` (final class) in `edu.jhu.cobra.commons.graph.storage`.
- **Relationships:** An `IndexedRoots` reads and writes the metadata entries of one `IStorage` through `getMeta` and `setMeta`, inside `IStorage.criticalSection`. It numbers with a [`MetadataCounters`](design-metadata-counters.md) of its own over the counter entry.
- **Abstract:** None.
- **Exceptions:** `ArithmeticException` when the count overflows `Long` or the number does not fit an `Int`; `IllegalArgumentException` when the stored counter is not an `IntVal`, at construction.
- **Dependency roles:** Stateful numbering: `IndexedRoots`. `StrVal` and `IntVal` of commons-value are the stored forms of the entries.

A caller that keeps one root node for each source of a graph (for example one for each file) needs the number of a root, the ID of the root of a number, the path of a number and the number of a path, across a reopened storage. The class keeps those in the metadata of the storage, one entry each, with no map in memory. The object retains the three caller-supplied prefixes and a counter for the supplied metadata key. The caller creates the Node and supplies its ID and path. Algorithm steps and bounds: [Indexed roots](spec-indexed-roots.md).

## Class / Type Specifications

### `IndexedRoots(storage: IStorage, counterKey: String, idKeyPrefix: String, pathKeyPrefix: String, numberKeyPrefix: String)` <a id="indexedroots"></a>

- **Visibility:** Public final class.
- **Responsibility:** Number the roots of one storage from 0 and answer the three lookups from the metadata entries.
- **State:** The counter, opened when the object is made from the stored value of `counterKey` (0 when absent). No other state.
- **Entries:** The counter entry `counterKey`, an `IntVal` holding the count of numbered roots; `idKeyPrefix + number`, a `StrVal` holding the root ID; `pathKeyPrefix + number`, a `StrVal` holding the path; `numberKeyPrefix + path`, an `IntVal` holding the number. The prefixes are concatenated as given.
- **Lifetime:** One object per storage and counter entry, as long as the caller numbers. It is thread-safe through the critical section of the storage; two objects over one storage and one counter entry do not see each other's unsaved counts, so the caller keeps one.

Code: `storage/IndexedRoots.kt`

## Function Specifications

### `add(rootId: NodeID, path: String): Int`

- **Visibility:** Public.
- **Responsibility:** Give the root `rootId` the next number and record its ID and path under it.
- **Behavior:** In one critical section: take the next count of the counter, the number is that count minus one; write the ID entry and the path entry of the number. The counter entry holds the count after the call, which is the number plus one. Three `setMeta` calls and no read of the entries.
- **Output:** The number: 0 for the first root of a storage, then one more for each call. **Errors:** `ArithmeticException` at overflow.
- **Verification:** `IndexedRootsTest` covers the first number, the count up, the stored entries and kinds, and the three writes.

### `idOf(number: Int): NodeID?`, `pathOf(number: Int): String?`

- **Visibility:** Public.
- **Responsibility:** Return the root ID or the path recorded for `number`.
- **Behavior:** One `getMeta` of the entry of the number. Null when the entry is absent or is no `StrVal`.
- **Verification:** `IndexedRootsTest` covers a found and an unknown number.

### `numberOf(path: String): Int?`

- **Visibility:** Public.
- **Responsibility:** Return the number recorded for `path` by `setNumber`.
- **Behavior:** One `getMeta` of the entry of the path. Null when the entry is absent or is no `IntVal`.
- **Verification:** `IndexedRootsTest` covers a found and an unknown path.

### `setNumber(path: String, number: Int)`

- **Visibility:** Public.
- **Responsibility:** Record `number` as the number of `path`, replacing an earlier record. The path need not belong to a root added by `add`; the caller decides when to record it.
- **Behavior:** One `setMeta` of the entry of the path as an `IntVal`.
- **Verification:** `IndexedRootsTest` covers the stored form and a replaced record.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.IStorage
import edu.jhu.cobra.commons.graph.storage.IndexedRoots
import edu.jhu.cobra.commons.graph.storage.criticalSection

class Sources(private val storage: IStorage) {
    private val roots = IndexedRoots(storage, "__count__", "root:", "path:", "number:")

    fun addSource(path: String): Int =
        storage.criticalSection {
            val id = createRootNode(path)
            roots.add(id, path).also { roots.setNumber(path, it) }
        }

    fun createRootNode(path: String): String = TODO("the caller's node creation")
}
```
