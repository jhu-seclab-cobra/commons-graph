# Nearest Targets

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[nearest targets design](design-algorithm-nearest-targets.md). The functions operate on nodes linked through a caller
function; they require no Graph or Storage instance.

## Distances and first successors

### Problem

Given target nodes and a function from a node to the nodes that lead to it, find for every node that reaches a target
its distance to the nearest target and the node it steps to first on a shortest path. Start rule: a target is at
distance 0 and is its own successor.

### Steps

1. For each target in the order given, store the successor `target` and the distance 0, and queue it.
2. While the queue is not empty, remove the node at its front.
3. For each node `source` of `incoming(node)` in the order given: when `source` has no successor, store `node` as
   its successor and the distance of `node` plus one, and queue it.
4. When the queue is empty, stop.

### Invariants

- Each target occurrence enters the queue. With non-null nodes only the first discovery queues a non-target. Each removal makes one `incoming` call.
- The queue holds nodes in nondecreasing distance, as each node enters the queue at the distance of the node
  that expanded it plus one, so the first reach of a node is at its smallest distance.
- The successor of a node is a node at one less distance, so following successors from a reached node ends at a
  target after as many steps as its distance.
- Among the nodes at the smallest distance that lead to a node, the one that comes first in the queue is its
  successor; ties inside one `incoming` list go to the earlier entry.

### Termination

For non-null nodes, finite target input and a finite reachable graph with finite adjacency lists exhaust the queue. Repeated targets repeat their expansion.

### Complexity

For non-null nodes, T target occurrences, V reached nodes and E incoming occurrences scanned including repeats, expected time is O(T + V + E) and space O(T + V). For the edges
`0 -> 1 -> 3` and `0 -> 2 -> 3` with target `3` and `incoming(3) = [1, 2]`, the search expands `3`, `1`, `2` and `0`;
node `0` has distance 2 and successor `1`.

## Projected steps

### Problem

From a node that reaches a target, list the steps of its path to the target through a caller projection, once per
node, with no step repeated twice in a row. Start rule: a node that reaches no target has no steps.

### Steps

1. When the start node has no successor, return the empty list.
2. Append `head` when it is not null and differs from the last step.
3. Set the current node to the start node.
4. Append `project(node)` under the same rule as step 2.
5. Take the successor of the current node. When it is the current node, append `terminal(node)` under the same rule
   and return the list.
6. Otherwise set the current node to the successor and return to step 4.

### Invariants

- The path has as many nodes as the distance of the start plus one, so `project` is called that many times.
- A step is appended only when it is not null and not equal to the last step of the list, so the list has no two
  equal steps next to each other.
- The target is the last node, and `terminal` is called once for it, after `project`.

### Termination

Each successor lies one distance closer to a target and the target is its own successor.

### Complexity

For a reached start at distance D, check membership once and look up D + 1 successors. Time and output space are O(1 + D). For the path `0, 1, 3` with the head
`a`, projection `a, a, b` and terminal `b`, the result is `a, b`.
