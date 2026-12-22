# Positive-Length Search

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[positive-length search design](design-positive-search.md). The function operates on nodes linked through a caller
function; it requires no Graph or Storage instance.

## Breadth-first search for a match

### Problem

From a start node, answer whether some node that a test accepts is reached by a path of at least one step. The test
runs on the neighbors of the nodes reached, in the order the neighbors are given, before the next node is expanded. The
start is not a match by itself; it counts only when a path of positive length returns to it.

### Steps

1. Queue the start. The mark set is empty.
2. While the queue is not empty, remove the node at its front and read its neighbors in the order given.
3. For each neighbor, skip it when it is marked; otherwise mark it.
4. Test the neighbor. When the test accepts it, return `true`.
5. Queue the neighbor unless it is the start, which step 2 already expanded.
6. When the queue is empty, return `false`.

### Invariants

- A node is marked when first reached as a neighbor, so the test runs once per distinct neighbor, and the start only
  when a neighbor equals it.
- A node is expanded at most once: queued nodes are distinct neighbors other than the start, and the start is
  expanded first.
- The nodes are expanded in the order of their first reach, which is the order of the queue.
- The answer equals the answer of a search that tests every neighbor of every reached node, because the test of a
  marked node repeats an answer that was `false`.

### Termination

Each node is queued at most once and a finite structure has finitely many nodes; each neighbor list is finite.

### Complexity

For D distinct neighbors among A entries read, make D tests. Expected time is O(1 + A) and space O(1 + D), including pending neighbors. For `0 → [1, 2]`, `1 → [3, 4]`, `2 → [5]` with `3` accepted, the search expands `0` and `1` and tests
`1`, `2`, `3`. For `0 → [1]`, `1 → [0]` with `0` accepted it expands `0` and `1` and tests `1`, `0`, and the answer is
`true`.
