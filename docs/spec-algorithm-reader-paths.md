# Trail Search

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[trail search design](design-algorithm-reader-paths.md). The function operates on nodes linked through caller
functions; it requires no Graph or Storage instance.

## Trail enumeration

### Problem

From a list of start nodes, give every trail to an end node: a sequence of edges, each edge the incoming edge of the
node the previous edge came from, in which no edge occurs twice. A node may occur twice, since only edges are tested.
Start rule: a start that is an end gives the empty trail. Order rule: depth first, the edges of a node in the order
the caller gives them, the starts in the order given.

### Steps

1. For each start, in order: let the current node be the start.
2. If the current node is an end, give the chain and the node to the caller, then leave the node (step 5).
   Otherwise take the incoming edges of the node as a new iterator and push it.
3. Look at the iterator on top. Take its next edge that is not on the chain, skipping every edge that is.
4. If there is one, append it to the chain, mark it, make the node it comes from the current node and go to step 2.
5. If the iterator is used up, pop it. Leave the node: remove the last edge of the chain and unmark it; with an empty
   chain there is nothing to remove. Go to step 3.
6. When no iterator is left, the start is finished; go on to the next start.

### Invariants

- The chain has one edge fewer than the iterators on the stack while the search looks for an edge, and its edges are
  pairwise distinct.
- An edge is marked exactly while it is on the chain, so a left edge can join another chain.
- A node is tested by the end function once per arrival and its incoming edges are asked for once per arrival at a
  node that is not an end; an iterator skips an edge that is on the chain at the moment it looks at it.
- Each trail is handed over once, in depth-first order; the starts that lead to equal trails each give them.

### Termination

Every edge on the chain is distinct and the structure has finitely many edges, so a chain is never longer than the
number of edges, each iterator is finite and each step consumes an edge from an iterator or pops one.

### Complexity

Count S starts and A iterator entries examined over all arrivals, including dead ends and skips. Expected work outside callbacks is O(S + A), even with no completed trail. The number of trails can be exponential in the number of edges. For maximum chain length L, allow
O(L) for the chain, the marks and the iterators, with no copy of the chain. For `0 ← a(1), b(2)`, `1 ← c(3)`,
`2 ← d(3)` with end `3`, the search from `0` gives `a c` and `b d`, with five end tests and three incoming reads.
