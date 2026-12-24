# Transparent Members Design

## Design Overview

Code: `algorithm/TransparentMembers.kt`

- **Classes:** None; each function keeps its state in locals of one call.
- **Relationships:** `expandTransparentMembers` and `memberEdgeTo` read the same caller function `members` and the same test `transparent`, and are independent of each other.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the result; caller functions supply the members of a key, the test that makes a member transparent and the identity of an edge.

The functions live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, in the file `TransparentMembers.kt`. They name no Graph, Storage or Node ID type: the key type `K`, the payload type `P` and the edge identity type `I` are type parameters. A transparent member is a member that stands in place of its own members: a reader of a key sees the members behind it and not the member itself. The library knows no marker that makes a member transparent and no format of an edge identity; the caller passes both as functions. Steps and bounds: [Transparent members](spec-transparent-joins.md).

A caller whose members are the targets of one edge tag reads them with [Adjacency reads](design-adjacency-reads.md) inside `members`; the functions here take over after that read.

## Function Specifications

### `expandTransparentMembers(of: K, members: (K) -> List<Pair<K, P>>, transparent: (K) -> Boolean): List<K>`

- **Visibility:** Public `inline`; it calls only Kotlin standard library declarations, so the explicit API mode accepts it. `members` and `transparent` are inlined into the caller.
- **Responsibility:** Give the members of `of` with each transparent member replaced by its own members, one level deep.
- **Behavior:** `members(of)` is read once and its keys are taken in order. `transparent` is called once per key. A key that is not transparent keeps its place. A transparent key is replaced, at its place, by the keys of `members(key)`, read once, whose own members are not read and whose keys are not tested. After the first replacement the result holds each key once, at its first position. With no transparent key the keys of the first read are returned as they are.
- **Input:** A finite structure; `K` has stable equality and hash code. The payload of a member is ignored, so a caller whose members carry an edge number passes them unchanged.
- **Output:** The keys, as a list.
- **Cost:** One `members` call for `of` and one for each transparent key, one `transparent` call per key of `of`, and one set insertion per key after the first replacement. With no transparent key the only allocation is the list of keys.
- **Errors:** None for the documented input; an exception of a caller function reaches the caller unchanged.
- **Verification:** `TransparentMembersTest` covers one replacement with a nested transparent member kept, the reads and tests counted, and the unchanged first read.

### `memberEdgeTo(of: K, source: K, members: (K) -> List<Pair<K, P>>, transparent: (K) -> Boolean, edgeId: (K, K) -> I): Pair<I, P>?`

- **Visibility:** Public `inline`.
- **Responsibility:** Find the edge from `of` to the member `source`, directly or through one transparent member, with the identity and the payload of that edge.
- **Behavior:** `members(of)` is read once. The first member equal to `source` gives `edgeId(of, source)` and its payload, and no transparent member is tested or read. Otherwise the members of `of` are taken in order; for each transparent one, `members` of it is read once and its first member equal to `source` gives `edgeId(that transparent member, source)` and its payload. When none holds `source`, the result is null.
- **Input:** As `expandTransparentMembers`. `edgeId` builds the identity from the key that holds the edge and the member, so the caller owns the format.
- **Output:** The identity and the payload of the edge; null for no edge.
- **Cost:** Read the members of `of` once. A direct hit skips all transparency tests. Otherwise test each member reached and read the children of each transparent occurrence tried. Call `edgeId` once on success and never on a miss.
- **Errors:** None for the documented input.
- **Verification:** `TransparentMembersTest` covers the direct edge taken before a transparent member is tested, the first transparent member that holds the source, and an unknown source.

## Exception / Error Types

The functions introduce no exception type.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.expandTransparentMembers
import edu.jhu.cobra.commons.graph.algorithm.memberEdgeTo

val members = mapOf("n" to listOf("a" to 1, "t" to 2), "t" to listOf("b" to 3))
val keys = expandTransparentMembers("n", { members[it].orEmpty() }) { it == "t" }
check(keys == listOf("a", "b"))
val edge = memberEdgeTo("n", "b", { members[it].orEmpty() }, { it == "t" }) { holder, member -> "$holder-$member" }
check(edge == ("t-b" to 3))
```
