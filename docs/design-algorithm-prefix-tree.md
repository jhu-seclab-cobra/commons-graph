# Prefix Tree Design

## Design Overview

- **Classes:** `PrefixTree<K>` (mutable tree node) and `PrefixShape<K>` (data class, the frozen form of a node), in `PrefixTree.kt` and `PrefixShape.kt`.
- **Relationships:** A `PrefixTree` node owns a private mutable map from key to child node and exposes it as a read-only `Map`. `PrefixTree.shape` builds a `PrefixShape` from the shapes of the children. The tree is independent of the other functions of `edu.jhu.cobra.commons.graph.algorithm`.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin `HashMap` holds the children; `java.util.Map.copyOf` freezes the children of a shape; a caller supplies the key type and the sequences.

The classes live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module. They name no Graph, Storage or Node type: the key type `K` is a type parameter that is never null, so a caller whose keys are strings, node ID pairs or any other value with stable equality and hash code uses them unchanged. How a caller turns its own data into a sequence of keys belongs to the caller. Steps and bounds: [Prefix tree](spec-algorithm-prefix-tree.md).

## Class Specifications

### `PrefixTree<K : Any>`

Code: `algorithm/PrefixTree.kt`

- **Visibility:** Public final class with a public constructor that takes no argument; the node it makes is a root.
- **Responsibility:** Hold the sequences added to it as one node for each distinct prefix.
- **State:** A private `HashMap<K, PrefixTree<K>>` of the children, and the shape, built on first read.
- **Thread safety:** None. A tree is built by one thread; the shape is built without a lock.
- **Verification:** `PrefixTreeTest` covers the shared prefix, the key comparison, the empty sequence and the root alone.

### `PrefixTree.children: Map<K, PrefixTree<K>>`

- **Visibility:** Public read-only property; the map is a view of the live children, so it reflects a later `add`.
- **Output:** The child node under each key that follows this node's prefix in some added sequence; empty at a leaf.

### `PrefixTree.shape: PrefixShape<K>`

- **Visibility:** Public read-only property, computed lazily without a lock.
- **Behavior:** The first read builds the shape of this node from the shapes of its children, so a read at the root builds every node once; later reads return the same object. The children map of a shape is an immutable copy, so an `add` after a read changes no shape already read. A node whose shape was read keeps that shape.
- **Cost:** O(nodes below this node) once for each node, and no cost on later reads.
- **Verification:** `PrefixTreeTest` covers equal shapes of equal trees and a shape read before an `add`.

### `PrefixTree.add(keys: Iterable<K>)`

- **Behavior:** Walks from this node along `keys` in order and creates a child for each key the node does not hold. An empty sequence adds no node.
- **Cost:** One hash lookup for each key.
- **Errors:** None for the documented input; the keys must have stable equality and hash code while the tree lives.

### `PrefixTree.Companion.of(sequences: Iterable<Iterable<K>>): PrefixTree<K>`

- **Behavior:** Makes a root and calls `add` with each sequence in order. No sequence gives the root alone.

### `PrefixShape<K : Any>(children: Map<K, PrefixShape<K>>)`

Code: `algorithm/PrefixShape.kt`

- **Visibility:** Public data class; equality and hash code are structural, so two shapes with the same keys at the same positions are equal and have one hash code.
- **Responsibility:** A value that stands for the part of a tree below a node and can serve as a part of a map key or a cache key.
- **Verification:** `PrefixTreeTest` covers equality, hash code and inequality of different trees.

## Exception / Error Types

The classes introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.PrefixTree

// Three routes of stops; the first two share the prefix a, b.
val routes = listOf(listOf("a", "b", "c"), listOf("a", "b", "d"), listOf("a", "e"))
val tree = PrefixTree.of(routes)

check(tree.children.keys == setOf("a"))
check(tree.children.getValue("a").children.keys == setOf("b", "e"))

// The shape compares by structure and is safe to keep as a map key.
val same = PrefixTree.of(routes.reversed())
check(tree.shape == same.shape)
```
