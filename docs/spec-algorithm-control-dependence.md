# Control dependence

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[control dependence design](design-algorithm-control-dependence.md). The operation works on a finite adjacency map; it
requires no Graph or Storage instance.

## Control dependence pairs

### Problem

Given the successor lists of a flow graph in which every node is a key, an exit node, a projection of a node, a
choice of one node of a component and a pair limit, return the distinct pairs (decision, dependent) of projected
nodes: a node depends on a decision when it lies on the path of a target of the decision in the Dominator tree of the
reverse graph, up to the Immediate dominator of the decision, and not on the path of every target. The definition
follows [@ferrante_program_1987]. When there are more distinct pairs than the pair limit, the result says so and
holds no pair.

### Steps

1. Copy the successor lists. Add an edge into the exit from each node other than the exit with no successor.
2. Collect the nodes that reach the exit: the nodes reachable from the exit in the reverse of the copy.
3. For each Strongly connected component of the other nodes whose members have only members as successors, call the
   exit representative callback with the component and add an edge into the exit from the node it returns.
4. Compute the Immediate dominator of each node in the reverse of the copy, rooted at the exit: the post-dominator
   tree.
5. For each key of the successor lists in iteration order whose list has at least two targets, take the parent of the
   key in the tree as the stop node. For each target in list order, collect the projections of the nodes on the tree
   path from the target up to the stop node, the stop node excluded, in path order; a target that is the stop node
   gives the empty path.
6. Before the next decision, remove from every path the projected nodes that all paths of the decision hold. Emit the
   pair of the projected decision and each remaining node, in the order of the paths, unless it was emitted before.
   When a new pair would exceed the pair limit, end the computation without pairs.

### Invariants

- After step 3 every node reaches the exit in the copy, so the tree holds every node but the exit.
- The edges added in steps 1 and 3 are local to the call; the input lists and the returned pairs hold none of them.
- Nodes are compared by their projection when the paths of a decision are compared, and the pairs hold projections.
- At every step the emitted pairs are distinct and at most the pair limit.

### Termination

The input is finite; steps 1 to 4 consume it once each. In step 5 each parent step of a path moves one node up the
tree, and a target with no parent before the stop node fails with an `IllegalArgumentException`.

### Complexity

Let V be the nodes, E the successor occurrences including the added edges, K the most targets of one decision, L the
pair limit and T(V, E) the time of `immediateDominators`. Steps 1 to 4 take O(V + E + T(V, E)) time and O(V + E)
space. Step 5 walks at most V nodes for each target, so the paths of all decisions take O(E V) time and call `project`
once for each path element. The paths of one decision take O(K V) space and are dropped before the next decision.

The pairs of one call are at most L. The computation stops at that bound and the relation is unknown: no pair is
returned. The pairs therefore take O(min(E V, L)) space, and no more than L of them exist at any time. Without the
bound the relation itself is quadratic: the join node of each of d nested conditionals whose statements can also leave
to the exit depends on every decision nested in that conditional. Hash-map operations assume constant expected cost.

For `d → a, b; a → j; b → j; j → exit`, the stop node of `d` is `j`, the paths are `{a}` and `{b}`, and the pairs are
`(d, a)` and `(d, b)`. With a pair limit of 1 the computation ends at `(d, b)` and returns no pair.
