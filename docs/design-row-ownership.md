# Row Ownership Design

## Design Overview

- **Functions:** `AbcMultipleGraph.holdsRow` (public inline extension) in `edu.jhu.cobra.commons.graph`, file `RowOwnership.kt`.
- **Relationships:** Reads `AbcMultipleGraph.storage`, `AbcMultipleGraph.getNode`, `AbcNode.doUseStorage`, `StorageDelegate.delegate`, `IStorage.containsNode` and `IStorage.lookupNodeId`. It writes nothing and takes no critical section.
- **Exceptions:** None of its own; an exception of the role test propagates.
- **Dependency roles:** The role test is a function of the caller that reads the row; the function holds no property name and no node type of an application.

`StorageDelegate` (public interface) is a storage decorator that preserves its delegate's row identities; `holdsRow` follows `StorageDelegate.delegate` towards the graph's storage. At each step, [the node](design-entity.md#abcnode) recognizes both the same storage instance and content views with the same row owner (`interpretation ?: registered`).

Code: `storage/StorageDelegate.kt`

A node object can name a row of a storage that the graph does not use, a row that was deleted, a row that now carries another ID, or a row the graph registered for another node object. A caller that must accept only a row the graph's storage persists, and optionally only a row the graph holds, calls `holdsRow` instead of repeating the four reads. Steps and bounds: [Row ownership](spec-row-ownership.md).

## Function Specifications

### `AbcMultipleGraph<*, *>.holdsRow(node: AbcNode, requireClaim: Boolean, roleMatches: (Int) -> Boolean = { true }): Boolean`

Code: `RowOwnership.kt`

- **Visibility:** Public inline; `node` may belong to another graph.
- **Behavior:** Returns true only when all of these hold, tested in this order with the first failure ending the test: the storage `node` uses is `storage` or a delegate reached by `StorageDelegate.delegate`; `storage` contains the row `node.storageId`; that row carries the ID `node.id`; the claim holds (this graph has a node of that ID and the node is at the row, or it has none and `requireClaim` is false); `roleMatches(row)` returns true.
- **Parameters:** `requireClaim`, whether a node that this graph has not registered fails the claim; `roleMatches`, the role test of the caller, which accepts every row by default.
- **Output:** One Boolean. `roleMatches` runs at most once, last, on a row that exists, carries the ID and holds the claim, and it reads the row of `storage`, so a property the node object overrides plays no part.
- **Cost:** One pass along the delegate chain, one row probe, one ID read, one node lookup and at most one `roleMatches` call.
- **Errors:** None of its own.
- **Verification:** `RowOwnershipTest` covers a delegate in the chain, a storage outside it, a deleted row, a row with another ID, a claimed node, a claim at another row, an unclaimed node with and without `requireClaim`, and the role test false and skipped.

## Caller Examples

```kotlin
// A graph that accepts a node of another graph on its storage only when the row has the header role.
fun GraphOfHeaders.holdsHeader(header: AbcNode, claimed: Boolean): Boolean =
    holdsRow(header, requireClaim = claimed) { row -> storage.getNodeProperty(row, "role") == StrVal("HEADER") }
```
