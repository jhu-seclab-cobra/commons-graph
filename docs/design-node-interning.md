# Node Interning Design

## Design Overview

- **Classes:** None. One public top-level inline function `internNode` in `edu.jhu.cobra.commons.graph` (file
  `NodeInterning.kt`).
- **Relationships:** Uses [`NodeID`](design-entity.md#nodeid) as the key type and operates over any non-null node type
  `N`, including [`AbcNode`](design-entity.md#abcnode) subclasses and graph-access node views. Takes no lock and holds
  no graph state.
- **Abstract:** None.
- **Exceptions:** None of its own; any exception raised by `lookup`, `validate` or `create` propagates unchanged.
- **Dependency roles:** Stateless helper for stable-key node lookup, hit validation and miss creation.

Callers that represent a value or structural construct by at most one [Node](glossary/glossary-graph.md#node) derive a
stable [`NodeID`](design-entity.md#nodeid) key (for example from a structural template or from
[framedDigestHex](design-framed-digest.md)), look up that key, check a stored hit against the caller's expected content
and allocate plus initialize a new Node only on a miss. `internNode` captures that lookup-validate-create sequence while
keeping key derivation, validation rules, node creation and locking with the caller. Steps and bounds:
[Node interning](spec-node-interning.md).

## Function Specifications

### `internNode(key, lookup, validate, create)`

Code: `NodeInterning.kt`

```kotlin
public inline fun <N : Any> internNode(
    key: NodeID,
    lookup: (NodeID) -> N?,
    validate: (N) -> Unit = {},
    create: (NodeID) -> N,
): N
```

- **Visibility:** Public top-level inline function in `edu.jhu.cobra.commons.graph`.
- **Responsibility:** Return the existing Node stored under `key` after validating it, or allocate and initialize a new
  Node under `key` when none exists.
- **Parameters:**
  - `key`: the stable [`NodeID`](design-entity.md#nodeid) supplied by the caller.
  - `lookup`: returns the existing Node under `key`, or `null` when absent.
  - `validate`: checks a stored Node returned by `lookup`; runs on a hit only (default: no-op).
  - `create`: allocates and initializes the Node under `key`; runs on a miss only.
- **Returns:** The validated existing Node on a hit, or the newly created Node on a miss.
- **Errors:** Propagates any exception thrown by `lookup`, `validate` or `create`. A failure in `validate` aborts before
  `create` runs.
- **Locking and allocation:** Enters no critical section; callers that need atomic lookup and creation invoke
  `internNode` inside their own critical section. The function is `inline`, so its lambdas allocate no closure object
  and a hit performs no node allocation or property copy beyond what `lookup` and `validate` perform.
- **Verification:** `NodeInterningTest` checks a validated hit, a failing hit validation and a miss with initialization.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.AbcMultipleGraph
import edu.jhu.cobra.commons.graph.AbcNode
import edu.jhu.cobra.commons.graph.GraphWrite.Companion.atomic
import edu.jhu.cobra.commons.graph.NodeID
import edu.jhu.cobra.commons.graph.internNode
import edu.jhu.cobra.commons.value.strVal

fun <N : AbcNode> AbcMultipleGraph<N, *>.getOrAddKeyedNode(
    key: NodeID,
    expectedTag: String,
): N =
    storage.atomic {
        internNode(
            key = key,
            lookup = { getNode(whoseID = it) },
            validate = { existing ->
                check(existing["tag"] == expectedTag.strVal) {
                    "Node ${existing.id} holds a different tag"
                }
            },
            create = { id ->
                addNode(withID = id).also { it["tag"] = expectedTag.strVal }
            },
        )
    }
```
