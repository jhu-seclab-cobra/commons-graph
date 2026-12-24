# Partition Membership Design

## Design Overview

- **Classes:** `PartitionMembership<K>`, the state of one request over partitions.
- **Relationships:** `orderByPartition` takes the eligibility test of a caller, which a caller builds from `PartitionMembership.holds`.
- **Abstract:** None. `PartitionMembership` is open so that a caller names its own request type and fixes the global key once.
- **Exceptions:** None.
- **Dependency roles:** Data holder with its own invariant: `PartitionMembership`. Helper without state: `orderByPartition`. `NodeID` identifies the looked-up elements; the partition key type `K` and the entry type of the order are the caller's.

The declarations live in `edu.jhu.cobra.commons.graph.partition` in the core `commons-graph` module. A partition is a
group of elements that a caller names by a key; the library knows no partition kind. An element is stored in a graph
under a `NodeID`, and it carries the keys of the partitions it belongs to as a property or by another rule of the
caller. A request is one run of a caller that reaches some partitions and looks up some elements. The library does not
read a graph or a Storage instance. Algorithm steps and bounds: [Partition membership](spec-partition-membership.md).

## Class / Type Specifications

### `PartitionMembership<K : Any>(globalKey: K, initialKeys: Set<K>?)`

Code: `partition/PartitionMembership.kt`

- **Visibility:** Public, open.
- **Responsibility:** Own the partitions one request reaches and the elements it looked up, and decide whether the request holds an element.
- **State:** A volatile reached set, replaced as a whole and never changed in place, where null stands for every partition; a concurrent set of looked-up `NodeID`s; the immutable global key.
- **Methods:** `reach`, `lookUp`, `holds`; their steps are in the spec.
- **Lifetime:** A request may change from restricted to unrestricted once. Looked-up elements remain recorded.
- **Concurrency:** Each method is safe to call from several threads. `reach` and `lookUp` make one update per call; `holds` reads the reached set once.

## Function Specifications

### `reach(key: K)`

- **Visibility:** Public.
- **Responsibility:** Record that the code of the partition `key` runs.
- **Behavior:** When the request is restricted and `key` is not in its set, every partition becomes reached; otherwise nothing changes.
- **Input:** Any key.
- **Output:** None. **Errors:** None.

### `lookUp(element: NodeID)`

- **Visibility:** Public.
- **Responsibility:** Record that the request looked up `element` itself.
- **Behavior:** Adds `element` to the looked-up set; adding it again changes nothing.
- **Input:** Any element identifier. **Output:** None. **Errors:** None.

### `holds(element: NodeID, keys: Set<K>): Boolean`

- **Visibility:** Public.
- **Responsibility:** Decide whether the request holds `element`, which belongs to the partitions `keys`.
- **Behavior:** True when every partition is reached, when `element` was looked up, or when a key of `keys` is in the reached set or equals the global key. An empty `keys` is held only by the first two.
- **Input:** An element and the keys of its partitions. **Output:** The decision. **Errors:** None.
- **Verification:** `PartitionMembershipTest` covers a restricted request, a request without initial keys, an unexpected and an expected visit, and a looked-up element.

### `orderByPartition(entries, partitionKeys, eligible, sortKey): Sequence<N>`

Code: `partition/PartitionOrder.kt`

- **Visibility:** Public.
- **Responsibility:** Order the entries a request holds: the entries without partition keys, then the eligible entries with keys.
- **Behavior:** Each entry is asked once for its keys. An entry with no keys is kept in its own order. An entry with keys is checked once by `eligible(entry, keys)`; an ineligible entry is dropped, and an eligible one is given one sort key and ordered by it after the entries without keys.
- **Input:** The entries; `partitionKeys: (N) -> Set<K>?`, null for an entry without a recorded partition; `eligible: (N, Set<K>) -> Boolean`, which a caller usually builds from `holds`; `sortKey: (N) -> String`, the text an eligible entry is ordered by. The result is computed in full before it is returned.
- **Output:** A sequence over the held entries. Entries with equal sort keys keep their own order. With no eligible entry the result is the entries without keys.
- **Errors:** None of its own; an exception of a caller function propagates.
- **Verification:** `PartitionOrderTest` covers the order, the dropped entry and one call per entry of each function.

## Exception / Error Types

No type is introduced.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.partition.PartitionMembership
import edu.jhu.cobra.commons.graph.partition.orderByPartition

class Entry(val id: String, val files: Set<String>?)

val request = PartitionMembership(globalKey = "<project>", initialKeys = setOf("a.php"))
request.lookUp("looked-up")
request.reach("b.php") // outside the restricted set: every partition is reached now

val entries = listOf(Entry("n1", null), Entry("n3", setOf("a.php")), Entry("n2", setOf("b.php")))
val held = orderByPartition(
    entries.asSequence(),
    partitionKeys = { it.files },
    eligible = { entry, files -> request.holds(entry.id, files) },
    sortKey = { it.id },
).map { it.id }.toList()
check(held == listOf("n1", "n2", "n3"))
```
