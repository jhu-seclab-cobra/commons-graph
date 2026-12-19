# Wrapped graph reads

Class: [design](design-wrapped-graph-reads.md). The class answers the structural reads of a graph with wrapped
entities, so that neither a returned entity nor the input of a predicate is an entity of the graph itself.

## Wrapped read

### Problem

Given a graph, a wrapper of Nodes and a wrapper of Edges, answer a read of the graph with the wrappers of its entities,
and run every predicate of the caller on a wrapper.

### Steps

1. `nodeIDs` returns `graph.nodeIDs`.
2. `node(id)` returns `wrapNode(n)` for `n = graph.getNode(id)` and null when `n` is null.
3. `nodes(p)` maps `graph.getAllNodes()` through `wrapNode`, then keeps the wrappers that `p` accepts; `edges(p)` does
   the same with `getAllEdges` and `wrapEdge`.
4. `outgoing(of)` maps `graph.getOutgoingEdges(of)` through `wrapEdge`; `incoming(of)` maps `getIncomingEdges(of)`.
5. `children(of, c)` calls `graph.getChildren(of)` with the condition `e -> c(wrapEdge(e))` and maps the Nodes it
   returns through `wrapNode`; `parents`, `descendants` and `ancestors` do the same with `getParents`,
   `getDescendants` and `getAncestors`.

### Invariants

- The answer holds the entities of the graph's own read, in its order, each passed through the wrapper once and
  nothing else: no second copy of a property and no entity of the graph.
- A predicate sees a wrapper only. `nodes` and `edges` wrap before they filter, so a rejected entity is wrapped too; an
  Edge condition of a traversal receives a freshly wrapped Edge for each Edge the graph asks about.
- The graph's visibility rules, snapshot rules and laziness hold: each returned sequence is the graph's sequence
  mapped, and nothing is read before it is iterated, except the one `getNode` of `node`.

### Termination

Each read ends as the graph's read ends; the wrappers and predicates are called a bounded number of times per entity.

### Complexity

The cost of the graph's read plus one wrapper call per returned entity, and one wrapper call per Edge a traversal
tests for `edgeCond`. The class adds no pass and no storage.
