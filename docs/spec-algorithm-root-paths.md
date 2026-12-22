# Root paths

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[root paths design](design-algorithm-root-paths.md). The function works on values linked through a caller function; it
requires no Graph or Storage instance.

## Enumerating the paths to roots

### Problem

From a start value, list every finite path that follows predecessors and ends at a value the caller selects as a
root. A path may not contain two values with the same key, and a value the caller marks not eligible cannot lie on a
path. Each path carries the steps its predecessors add. The search explores distinct paths separately. Equal root and step lists produce one result at the first insertion position. The number of results can be exponential in the number of values.

### Steps

1. Push the start value with no steps and no earlier keys on a stack.
2. Pop the top entry. If its value is not eligible, take the next entry. Compute its key; if the key is among the
   earlier keys of the entry, take the next entry.
3. Ask `root` for the value. When it returns a root with its steps, add `RootPath(root, rootSteps + pathSteps)` to the
   result set and take the next entry.
4. Otherwise ask `predecessors` for the value. For each predecessor and step in the order returned, push an entry of
   the predecessor with `listOf(step) + pathSteps` and the earlier keys plus this value's key.
5. Repeat from step 2 until the stack is empty; return the result set.

### Invariants

- The earlier keys of an entry are the keys of the values on its path from the start, and no key repeats on a path.
- The steps of an entry are the steps of its predecessors on the path, the one nearest the entry first.
- A value ends in exactly one way for each path: no result, a root path, or a push for each predecessor.
- The result set keeps the order of insertion, and an equal result inserted twice stays at its first position.

### Termination

Every pushed entry adds a key that is not among the earlier keys of its path, and the entry of a repeated key is
dropped, so a path has at most as many entries as there are distinct keys. A finite predecessor relation gives a
finite number of paths, and the stack empties.

### Complexity

For a path prefix, at most four calls of the caller functions: `eligible`, `keyOf`, `root` and `predecessors`. For
each extension, one copy of the step list and one copy of the key set, so a prefix of length L costs O(L) time and
space. The stack holds the entries not yet taken. The time is the number of path prefixes times their length, which is
exponential in the number of values in the worst case. For
`a` with the predecessors `b` and `c`, both led to by `r`, the result holds two paths to `r`, the one through `c`
first because the last pushed predecessor is taken first.
