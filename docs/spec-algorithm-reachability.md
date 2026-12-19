# Recursive Reachability

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[reachability design](design-algorithm-reachability.md). The class operates on nodes linked through a caller
function; it requires no Graph or Storage instance.

## Reached from a start

### Problem

Given a start test and a function from a node and a key to the nodes that lead to it, answer whether a start node
reaches a node, for each (node, key) pair a caller asks. The predecessor function may ask the same object again,
including for the pair being solved. Start rule: a start node reaches itself.

### Steps

Let `known` be the cache, `running` the pairs being solved and `assumptions` a counter, all starting empty and zero.

1. `reached(node, key)`: when `known` holds the pair, return its answer.
2. When the pair is in `running`, add one to `assumptions` and return `false`; no cache entry is written.
3. Otherwise add the pair to `running` and read `assumptions` as `before`. Run the search of steps 4 to 8 from `node`.
4. Give the root the successor `root` and push it on a stack.
5. While the stack is not empty, pop a node. The decided answer of a node other than the root is its `known` entry
   for the key. Skip a node decided `false`. When a node is decided `true` or is a start node, go to step 7.
6. Otherwise take `predecessors(node, key)` in the order given. For each predecessor without a successor, give it
   the successor `node` and push it. Return to step 5.
7. Success: from the reached node follow the successors back to the root and write `known` as `true` for every node
   on that path, the reached node and the root included. The search answers `true`.
8. Failure (the stack is empty): when `assumptions` still equals `before`, write `known` as `false` for every node
   that has a successor. The search answers `false`.
9. Remove the pair from `running`. Write the answer to `known` when it is `true` or when `assumptions` equals
   `before`. Return the answer.

### Invariants

- A node gets a successor once per search, so it is pushed and expanded at most once per search.
- The search reads no `known` entry for its own root, and a pair is in `running` for exactly as long as its search
  runs.
- A `true` entry is final: it was written from a path of nodes that lead to a start node, and a path stays valid
  when the predecessor function is stable.
- A `false` entry is written only when no request was answered for a running pair during its search, so no
  `false` rests on an answer given for an open pair.
- `predecessors` is called from inside a search, so the object is re-entered; the visited map, the stack and the
  successors are locals of one search and are not shared by the nested searches.

### Termination

A pair is solved at most once at a time, so a recursive request ends in step 2. Each search pushes each node at most
once and a finite structure has finitely many nodes. Searches nest as deep as the chain of pairs the predecessor
function asks for, and each nested pair is distinct from the pairs it nests in.

### Complexity

Time O(V + A) per search for V visited nodes and A predecessors read; space O(V) per open search plus the cache,
which holds one entry per decided pair. A search that failed after an assumption is repeated by the next request,
which the cache cannot avoid without a stale `false`. For `3 -> 2 -> 1 -> 0` with `0` the start, the first question
for `3` calls `predecessors` for `3`, `2` and `1` and caches `true` for `3`, `2`, `1` and `0`, so the question for `2`
calls nothing. A pair whose predecessor function asks for the pair itself and finds no start is searched on each question.
