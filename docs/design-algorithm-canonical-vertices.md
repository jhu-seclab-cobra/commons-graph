# Canonical Vertices Design

## Design Overview

- **Classes:** None; one public function in `CanonicalVertices.kt`.
- **Relationships:** Independent of the other functions of `edu.jhu.cobra.commons.graph.algorithm`. [Neighbor grouping](design-algorithm-neighbor-grouping.md) groups neighbors found from sources and keeps all of them; this function keeps one vertex for each identity.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the kept vertices; caller functions supply the identity of a vertex, its ID and the text key of an identity.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module. It names no Graph, Storage or Node type: the vertex type `V` and the identity type `I` are type parameters, and the ID is a `NodeID`. A caller whose identity needs a graph read supplies that read in `identityOf`. Steps and bounds: [Canonical vertices](spec-algorithm-canonical-vertices.md).

## Function Specifications

### `canonicalVertices(vertices: Iterable<V>, identityOf: (V) -> I, idOf: (V) -> NodeID, orderKey: (I) -> String): List<V>` <a id="canonicalvertices"></a>

Code: `algorithm/CanonicalVertices.kt`

- **Visibility:** Public `inline`; `V` is non-null, `I` has stable equality and hash code. It calls only Kotlin standard library declarations and the public `NodeID`, so the explicit API mode accepts it.
- **Responsibility:** Reduce vertices to one vertex for each identity, the vertex with the lowest ID, ordered by the text key of the identity.
- **Behavior:** `identityOf` runs once for each input vertex, in input order. A vertex replaces the kept vertex of its identity only when its ID is lower as text. `orderKey` runs once for each identity, and the kept vertices are sorted by its answer with a stable sort.
- **Input:** A finite iterable that may repeat a vertex or hold several vertices of one identity. `identityOf` gives the same answer for a vertex each time.
- **Output:** The kept vertices; identities with equal keys keep the order of the first input vertex of each identity. An empty input gives an empty list.
- **Cost:** One `identityOf` call per input vertex, one map insertion or lookup per input vertex, one `orderKey` call per kept vertex and one sort of the kept vertices.
- **Errors:** None for the documented input. An exception of a caller function reaches the caller unchanged.
- **Verification:** `CanonicalVerticesTest` covers the lower ID as text, the order by key, an empty input and one identity, the call counts, and equal keys.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.canonicalVertices

class Vertex(val id: String, val identity: String)

// Alternatives of one value in any order give the same list.
fun alternatives(found: List<Vertex>): List<Vertex> =
    canonicalVertices(found, Vertex::identity, Vertex::id, { it })

val kept = alternatives(listOf(Vertex("b", "y"), Vertex("a", "y"), Vertex("c", "x")))
check(kept.map { it.id } == listOf("c", "a"))
```
