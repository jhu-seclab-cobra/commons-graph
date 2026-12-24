# Component Classification Design

## Design Overview

- **Classes:** None; the function keeps its state in locals of one call.
- **Relationships:** `classifyComponents` expands the unclassified predecessor closure from `root`, runs [`tarjanScc`](design-algorithm.md) once on that expansion, and records one boolean per component in `classified`.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type.
- **Dependency roles:** Kotlin collections hold the expansion map and traversal stack; caller functions supply the incoming neighbors and mark predicate of a key. No graph, label or storage type is named.

The function lives in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, beside `tarjanScc` ([Graph algorithm design](design-algorithm.md)). It accepts any key type `K` with stable equality and hash codes.

A completed predecessor closure cannot reach a later unseen key, so no earlier strongly connected component can merge with a later expansion. Dropping edges to keys already in `classified` keeps each call restricted to newly reached keys without changing component membership.

## Function Specifications

### `classifyComponents(root: K, classified: MutableMap<K, Boolean>, predecessors: (K) -> Iterable<K>, isMarked: (K) -> Boolean): Boolean` <a id="classifycomponents"></a>

Code: `algorithm/ComponentClassification.kt`

- **Visibility:** Public `inline`; calls only Kotlin standard library declarations and `tarjanScc`, so callers allocate no lambda object.
- **Responsibility:** Classify `root` and every unclassified key reachable from it over `predecessors` by whether its strongly connected component in that expansion holds a key accepted by `isMarked`, and retain every component's boolean in `classified`.
- **Behavior:** If `root` is already in `classified`, return its stored value without calling `predecessors` or `isMarked`. Otherwise expand backward from `root` with an explicit work stack, reading `predecessors` once per unclassified key reached and dropping neighbors already in `classified`. Run `tarjanScc` once on the expansion map; for each component, evaluate `isMarked` until one key holds (or all members are tested) and store that boolean in `classified` for every member of the component. Return `classified.getValue(root)`.
- **Inputs:**
  - `root: K` — starting key to classify; `K` has stable equality and hash code.
  - `classified: MutableMap<K, Boolean>` — caller-owned map of classifications retained across calls, not mutated concurrently during the call.
  - `predecessors: (K) -> Iterable<K>` — returns the incoming neighbor keys of an unclassified key; pure over the expansion.
  - `isMarked: (K) -> Boolean` — predicate marking a key; called at most once per key of the expansion.
- **Output:** The boolean stored for `root` in `classified`.
- **Bounds:** Let V' be the unclassified keys reachable from `root` over unclassified keys and E' the predecessor occurrences read from them. If `root` is in `classified`, O(1) time and O(1) auxiliary space with 0 `predecessors` calls and 0 `isMarked` calls. Otherwise `predecessors` runs V' times (once per unclassified key, never for a key in `classified`), `isMarked` runs at most V' times (at most once per key in the expansion), `tarjanScc` runs once in O(V' + E') time and O(V') space, and `classified` gains V' entries. Auxiliary space is O(V' + E') for the expansion map and explicit stack, independent of the JVM call stack.
- **Errors:** None for the documented input; an exception from `predecessors` or `isMarked` reaches the caller.
- **Verification:** `ComponentClassificationTest` covers a cycle with a marked key, a cycle without a marked key, a key outside a cycle, reuse dropping edges to classified keys, and a second call with a classified root reading nothing.

## Exception / Error Types

The function introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.classifyComponents

val predecessors = mapOf("header" to listOf("body"), "body" to listOf("header"), "after" to listOf("body"))
val classified = HashMap<String, Boolean>()
check(!classifyComponents("after", classified, { predecessors[it].orEmpty() }) { it == "header" })
check(classifyComponents("body", classified, { predecessors[it].orEmpty() }) { it == "header" })
```
