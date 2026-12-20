# Paths and sibling order

The [public functions](design-algorithm-sibling-order.md) leave the order of siblings to the caller.

## Path from the top

### Problem

Given a start node and a finite chain of parent edges, return the edges from the top down to the start.
The caller selects a parent edge for a node and supplies the source of an edge. Either may be absent.

### Steps

1. Read the parent edge of the start node.
2. While an edge is present, append it to the result and read its source.
   If the source is absent, stop the loop. Otherwise read the parent edge of that source.
3. Reverse the result in place and return it.

An absent first edge gives an empty list. An edge with no source remains in the result.

### Invariants

- Before each append, the result holds exactly the edges already followed, nearest the start first.
- Reversing this order places each parent edge before the edge that led to it.

### Termination

Each append consumes one edge of the finite chain.

### Complexity

For n edges there are n source reads and n parent edge reads, plus one parent edge read
if the chain ends at a node. With constant-time reads, time is O(n + 1) and the result takes
O(n) space with O(1) additional space.

## First pair with different keys

### Problem

Given two lists and a key function, return the two elements at the earliest shared position
where their keys differ, in input order. Return null if there is no such position.

### Steps

1. Start at the first position.
2. While both lists have that position, read both elements and compare their keys once.
   Return the pair if the keys differ. Otherwise advance one position.
3. Return null.

This gives null for equal lists, an empty list and a list whose keys form a prefix of the other.

### Invariants

- All earlier positions have equal keys.
- No later position has been read.

### Termination

Each equal comparison reduces the remaining length of the shorter list by one.

### Complexity

For k compared positions there are 2k key calls. Time is O(k + 1) for constant-time indexing,
size, key extraction and equality. Space is O(1). Only a differing pair requires a result object.
