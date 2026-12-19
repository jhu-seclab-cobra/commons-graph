# Component order

Terms: [graph algorithms](glossary/glossary-algorithm.md). Function contracts: [component order design](design-algorithm-component-order.md). The three declarations operate on the finite directed adjacency maps of [Graph algorithms](spec-algorithm.md); they require no Graph or Storage instance. An edge from `a` to `b` means `a` depends on `b`.

## Placement of components

### Problem

Input: a graph and a comparator over components. Output: the strongly connected components (SCCs) of the graph in an order where each component follows every distinct component it has an edge into. Among the components that may come next, the one the comparator ranks first comes first. A dependency cycle lies in one SCC and is placed as one component.

### Steps

1. Compute the components with `tarjanScc` and number them by their position in its result. Map each node to its component number.
2. For each component, collect the set of component numbers its nodes have edges into, without the component's own number. Its size is the number of components the component waits on; append the component number to the dependents list of each of them.
3. Put every component that waits on none in a priority queue ordered by the comparator.
4. Remove the lowest component from the queue and append it to the result. For each of its dependents, lower the number it waits on by one; add the dependent to the queue when the number reaches zero.
5. Repeat step 4 until the queue is empty.

### Invariants

- A component enters the queue once, when the number it waits on first reaches zero, and leaves it once.
- A component is appended only after every component it depends on.
- The queue holds only components whose dependencies are all placed.

### Termination

The components form an acyclic condensation, so some component waits on none while any is unplaced. Each step 4 places one component, so the loop ends after C steps for C components.

### Complexity

V is the number of distinct nodes, E the number of neighbor occurrences and C the number of components. Steps 1 and 2 take expected O(V + E) time and O(V + E) auxiliary space. The queue takes O(C log C) comparisons, each at the cost of the comparator; the result holds C components. In `a → z; b → z` with a comparator that ranks `a` before `b`, the order is `z`, `a`, `b`; with no edges the order is the comparator's alone.

## Closure over dependents

### Problem

Input: a graph and a predicate over components. Output: the nodes of each component the predicate accepts, and of each component with a node that has an edge into a node already in the output.

### Steps

1. Compute the components with `tarjanScc`; start with an empty result set.
2. For each component in that order, call the predicate on it. When it accepts, or when some node of the component has an edge into a node of the result set, add every node of the component to the result set.
3. Return the result set.

### Invariants

- When a component is visited, every component it depends on was visited, so the result set holds exactly the nodes of the joined components among them.
- The predicate is called once per component, in the order of step 2.

### Termination

Step 2 visits each of the C components once and reads each edge at most once.

### Complexity

Expected O(V + E) time and O(V) auxiliary space, plus C calls of the predicate. In `a → b → c` with a predicate that accepts the component of `c`, the result is `a`, `b` and `c`.

## Ranking holder

### Problem

Keep the rank of each node of a graph, the position of the node in the flattened `tarjanScc` order, and report when an edge seen later may require a new ranking.

### Steps

1. `rebuild(graph)` runs `tarjanScc`, numbers the nodes of the flattened result from zero, stores the numbers as the ranks and the graph as the ranked graph, clears the dirty flag and counts one build.
2. `observeEdge(from, to)` sets the dirty flag when `to` is in the required set and the ranked graph has no edge from `from` to `to`; otherwise it changes nothing.

### Invariants

- The dirty flag is set only by step 2 and cleared only by step 1.
- The ranks and the ranked graph come from the same `rebuild`; before the first `rebuild` both are empty.
- The required set is read at each `observeEdge`, so a caller may replace it between calls.

### Termination

Each operation runs a finite traversal or one lookup.

### Complexity

`rebuild` takes the time and space of `tarjanScc` plus O(V) for the ranks. `observeEdge` takes expected O(1) time for a collection of neighbors with constant-time membership, and a scan of the neighbors of `from` otherwise. The holder keeps the ranked graph by reference and copies nothing. With ranked edges `a → b → c` and `c` required, the edge `a → c` sets the flag, while `a → b` does not.
