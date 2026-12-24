# Level Reads Design

## Design Overview

- **Classes:** None; the function keeps its state in locals of one call, except the seen set the caller owns.
- **Relationships:** `readLevels` is independent of the other functions of the package. `forEachBreadthFirst` ([walk](design-algorithm-walk.md)) reads the adjacency of one key at a time and marks each key; this function reads a whole level in one call of the caller's batch function and marks groups of candidates, not the candidates.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type; an exception of a caller function reaches the caller.
- **Dependency roles:** A `LinkedHashSet` holds the batch of one level; the caller supplies the seen set, the expansion of a frontier, the group and the eligibility of a candidate, and the batch read.

The declaration lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, file `LevelReads.kt`. It names no Graph, Storage or Node ID type: the candidate type `N` and the group type `G` are type parameters. Steps and bounds: [Level reads](spec-algorithm-level-reads.md).

## Function Specifications

### `readLevels(inputs: List<N>, seen: MutableSet<G>, expand: (List<N>) -> Iterable<N>, group: (N) -> G?, eligible: (N) -> Boolean, readBatch: (Set<N>) -> List<N>)` <a id="readlevels"></a>

Code: `algorithm/LevelReads.kt`

- **Visibility:** Public `inline`; it calls only Kotlin standard library declarations, so the explicit API mode accepts it. The four function parameters are inlined into the caller, so a lambda of the caller may return from the caller.
- **Responsibility:** Test only the first candidate of each unseen group and read a batch only when it is nonempty.
- **Behavior:** The frontier starts as `inputs`. While it is not empty, `expand` gives its candidates in order. For each candidate, `group` gives its group; a candidate with no group is skipped. A group that is new to `seen` is added to `seen` at once, and then `eligible` is asked about the candidate; an eligible candidate joins the batch. A candidate whose group is already in `seen` is skipped without a call of `eligible`, so an ineligible first candidate of a group uses up the group. When the batch is empty the call ends; otherwise `readBatch` gives the next frontier.
- **Input:** `seen` is owned by the caller and keeps its content after the call, so a later call with the same set reads no group again. `readBatch` receives the batch in the order of its candidates and may return values that `expand` turns into candidates; it is called once per nonempty batch. `G` has stable equality and hash code.
- **Output:** None; the caller's functions carry the result.
- **Cost:** One `expand` call and at most one `readBatch` call per level, one `group` call per candidate and one `eligible` call per candidate of a group new to `seen`, so at most two selector calls per candidate. The batch is the only collection allocated per level.
- **Errors:** None for the documented input.
- **Verification:** `LevelReadsTest` covers a repeated group read once, an ineligible first candidate with the `eligible` calls counted, a candidate with no group, an empty frontier and the seen set kept for a later call.

## Exception / Error Types

The declaration introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.readLevels

// Candidates are strings, a group is the first letter, and reading a string gives the strings it names.
val names = mapOf("a1" to listOf("b1", "a2"), "b1" to listOf("c1"))
val read = mutableListOf<Set<String>>()
readLevels(
    inputs = listOf("a1"),
    seen = HashSet<Char>(),
    expand = { it },
    group = { it.first() },
    eligible = { true },
) { batch ->
    read += batch
    batch.flatMap { names[it].orEmpty() }
}
check(read == listOf(setOf("a1"), setOf("b1"), setOf("c1")))
```
