# Prefix tree

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[prefix tree design](design-algorithm-prefix-tree.md). The classes hold sequences a caller found; they require no
Graph or Storage instance.

## Sequences with shared prefixes

### Problem

A caller holds several sequences of keys, such as the routes of a map, that begin with the same keys. It wants one
node for each distinct prefix, so that a prefix shared by several sequences is one node it can visit once, and wants
the keys that may follow a prefix to be read from that node.

### Steps

1. A root stands for the empty prefix and has no child.
2. To add a sequence, start at the root. For each key in order, take the child of the current node under that key;
   when the node has none, make a child node under the key. The child becomes the current node.
3. To build a tree from sequences, make a root and add each sequence in order.

### Invariants

- A node has at most one child under a key, so two sequences that begin with the same keys share the nodes of that
  prefix.
- The nodes other than the root correspond one to one to the non-empty prefixes of the added sequences.
- An empty sequence adds no node; a tree built from no sequence is its root alone.
- Keys are equal when `equals` says so, and a key is looked up by its hash code.

### Termination

Step 2 reads a finite sequence once; step 3 reads a finite collection of sequences once.

### Complexity

`add` makes one hash lookup for each key, so `L` lookups for a sequence of `L` keys; a tree built from sequences of
total length `T` makes `T` lookups and holds at most `T + 1` nodes.

## Shape of a node

### Problem

A caller wants a value that stands for the part of the tree below a node, equal to the value of another node exactly
when the two nodes have the same keys at the same positions, and unchanged by a later `add`.

### Steps

1. The shape of a node is built on its first read: take the shape of each child, in any order, and make a shape
   whose children map holds them under their keys.
2. Freeze the map of children with an immutable copy.
3. Keep the shape on the node; later reads return it.

### Invariants

- The shape of a node holds one entry for each child the node had when the shape was built, under the same key.
- Two shapes are equal when their children maps are equal, so equality is structural to every depth.
- A shape read from a node does not change when the node later gains a child.
- Each node builds its shape once.

### Termination

Each node is read once and its children are finite; the recursion has the depth of the longest sequence.

### Complexity

O(nodes below the node) time and space the first time, and constant time later. The shapes of the children are
reused, not copied again, by the shape of their parent.
