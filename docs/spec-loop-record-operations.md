# Loop record operations

The [loop record](design-loop-record.md) holds one row per binding.
The [public functions](design-loop-record-operations.md) take the mapping and exclusion rules from the caller.

## List references

### Problem

Given a loop record and mappings for a [Node](glossary/glossary-graph.md#node), a
[Label](glossary/glossary-labels.md#label) and a back-edge source, return integer references in field order.

### Steps

1. Start with an empty list. Visit each binding in record order.
2. Append the node mapping of the binding, its path and each entry value in order.
3. For each back edge in order, append the source mapping of its source, the label mapping of its label
   if the result is present, and the node mapping of its value.
4. Return the list. An empty record gives an empty list. A mapping failure stops the traversal and reaches the caller unchanged.

### Invariants

Each visited field contributes one mapping call. Only a missing label result contributes no reference.
The list preserves repeated references.

### Termination

Each step advances through a finite list of bindings, entry values or back edges.

### Complexity

For B bindings, E entry values and W back edges, the traversal makes 2B + E + 3W mapping calls.
With constant-time mappings it takes O(B + E + W) time and uses O(B + E + W) space for one result list.

## Replace back edges

### Problem

Given ordered bindings, pairs of binding nodes and back-edge values, and a test for self references,
return the bindings with only their matching arrivals that pass the exclusion rule.

### Steps

1. Group the pairs once by binding node using map key equality. Append each value to its group in arrival order.
2. Visit the bindings in input order. Look up each binding node and take an empty group if absent.
3. Copy the binding, replacing its back edges with the group's values for which the self test returns false.
4. Return the copies. Groups without a binding contribute nothing. Empty input bindings give an empty list.

### Invariants

Each input binding has one output at the same position with the same node, path and entry values.
No previous back edge carries over. Retained arrivals keep their order and multiplicity.

### Termination

The grouping consumes each pair once. Each binding consumes one finite group.

### Complexity

For B bindings and A arrivals, grouping and replacement take O(B + A) expected time and O(B + A) space
with distinct binding nodes, constant-time hashing, equality and self tests. Each matching arrival is tested once.
If a node occurs in several bindings, each such binding traverses its group once and applies its own test.
