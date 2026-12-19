# Canonical vertices

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[canonical vertices design](design-algorithm-canonical-vertices.md). The function reduces vertices a caller found; it
requires no Graph or Storage instance.

## Lowest ID of each identity

### Problem

A caller holds alternative vertices of which several can stand for one value. A function of the caller gives the
identity of a vertex, two vertices with equal identities being one value. Keep one vertex for each identity, the one
with the lowest ID, so that the same alternatives in any order give the same vertices, and order the kept vertices by
a text key of their identity so that the result has one order.

### Steps

1. Keep an empty insertion-ordered map from an identity to a vertex.
2. For each input vertex in order, call the identity function once. When the map holds no vertex of that identity, or
   the ID of the vertex is lower as text than the ID of the held vertex, put the vertex under its identity. A replaced
   entry keeps its position in the map.
3. Call the order key once for each identity of the map, in map order, and pair it with the vertex.
4. Sort the pairs by key with a stable sort and return their vertices.

### Invariants

- The result holds one vertex for each identity that some input vertex had, and holds no other vertex.
- The vertex kept for an identity has the lowest ID among the input vertices of that identity; of two such vertices
  with one ID, the first in input order.
- The result is in the order of the keys; vertices with equal keys are in the order of the first input vertex of each
  identity.
- The identity function runs once for each input vertex and the order key once for each kept identity, so never for
  a vertex that another vertex replaced.

### Termination

Step 2 reads each vertex of a finite iterable once; steps 3 and 4 read the finite map once.

### Complexity

Expected O(V + K log K) time and O(K) auxiliary space for V input vertices and K kept vertices, with constant-time
hashing of an identity. For the vertices `b:y`, `a:y`, `c:x` the result is `c`, `a`: the identity `y` keeps `a`, the
lower ID, and the key `x` precedes the key `y`.
