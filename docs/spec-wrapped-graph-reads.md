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
- The Graph call precedes iteration. `AbcMultipleGraph` materializes structural results then, including traversal predicate calls. Result wrapping and the filters of `nodes` and `edges` run during iteration.

### Termination

Each read ends as the graph's read ends; the wrappers and predicates are called a bounded number of times per entity.

### Complexity

In addition to the Graph read, charge one wrapper per entity examined by `nodes` or `edges`, even on rejection. Other reads wrap each returned entity and each traversal Edge tested by `edgeCond` once.
