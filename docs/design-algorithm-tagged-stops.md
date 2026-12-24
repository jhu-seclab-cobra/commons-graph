# Tagged Stops Design

## Design Overview

- **Classes:** `TaggedStops<V, P, R>` holds four caller functions and no state; `StopTrace<P, R>` is the result of one trace and is built only by `TaggedStops.trace`.
- **Relationships:** Independent of the other declarations of the package. A reader of a position is a link from a source position to a receiving position; the stops move over those links, as values move over parents in [reverse propagation](design-algorithm-reverse-propagation.md), but each stop here keeps a tag that says which link it came through, and the trace walks the tags back.
- **Abstract:** None.
- **Exceptions:** No algorithm-specific exception type; an exception of a caller function, including `cancel`, reaches the caller.
- **Dependency roles:** Kotlin collections hold the worklists and the trace; the caller owns the table of each position, the readers of a position and the position each reader links.

The declarations live in `edu.jhu.cobra.commons.graph.algorithm` in the core `commons-graph` module, files `TaggedStops.kt` and `StopTrace.kt`. They name no Graph, Storage or Node ID type: the value type `V`, the position type `P` and the reader type `R` are type parameters. The reader type is also the tag, so a caller whose links carry data keeps that data on its reader. Steps and bounds: [Tagged stops](spec-algorithm-tagged-stops.md).

## Class Specifications

### `TaggedStops<V, P, R>(tableAt, readersOf, receiverOf, sourceOf)`

Code: `algorithm/TaggedStops.kt`

- **Visibility:** Public final class; `R` is non-null. `tableAt: (P) -> MutableMap<V, MutableSet<R?>>`, `readersOf: (P) -> Collection<R>`, `receiverOf: (R) -> P`, `sourceOf: (R) -> P`.
- **Responsibility:** Store a stop once per value, position and tag, hand the first stop of a value at a position on to the readers of that position, and trace the stops back from chosen positions.
- **State:** None. The tables belong to the caller, so a caller whose positions are objects keeps the table in the position.
- **Lifetime:** The object can be shared; it holds only the four functions.

### `add(value: V, at: P, tag: R?)`

- **Visibility:** Public.
- **Responsibility:** Record that `value` stopped at `at` under `tag`, and deliver it to the readers of `at` when it is the first stop of `value` there.
- **Behavior:** A worklist starts with the pair (`at`, `tag`). For a pair, the table entry of the value is created when absent; the pair is dropped when the tag is already in the entry. Otherwise the tag is added, and when the entry was empty before, each current reader of the position is queued as the pair (receiver of the reader, the reader). The worklist ends when it is empty.
- **Input:** `tableAt` returns the same map for the same position; `readersOf` is read when a first stop is stored, so a reader added afterwards gets no delivery from this call.
- **Output:** None; the tables change.
- **Cost:** One table lookup and one tag insertion per queued pair, one `readersOf` call per first stop of a value at a position, one pair allocated per queued pair. A stop of a value already stored at a position under the same tag costs one lookup.
- **Errors:** None for the documented input.
- **Verification:** `TaggedStopsTest` covers a repeated tag, a second tag, delivery to the readers of a position and to the readers of the receiver, and no second delivery.

### `trace(roots: Iterable<P>, accepted: (V) -> Boolean, cancel: () -> Unit): Map<V, StopTrace<P, R>>`

Code: `algorithm/StopTrace.kt`

- **Visibility:** Public.
- **Responsibility:** Return, for each accepted value stopped at a root, the positions its tags lead back to, the positions where it stopped directly and the readers it was delivered through.
- **Behavior:** A worklist of (value, position) pairs starts with each accepted value of each root's table, in the order of the roots and of each table. Before each pair `cancel` runs. A pair whose position the value's trace has visited is dropped. Otherwise the position is added to the visited positions, and each tag of the value at the position is read: a null tag adds the position to the direct stops, and a reader tag adds the reader to the readers and queues the value at the source of the reader.
- **Input:** Every queued position has the value in its table, since the tag that queued it was stored by `add`.
- **Output:** A map in the order the values were first visited; each `StopTrace` holds the three sets.
- **Cost:** One table lookup per new pair and one `sourceOf` call per reader tag read; one `cancel` call per queued pair, a dropped pair included.
- **Errors:** The exception of `cancel` ends the trace and leaves the tables unchanged.
- **Verification:** `TaggedStopsTest` covers the accepted filter, a position not led back to, the three sets and the cancellation count.

## Exception / Error Types

The declarations introduce no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.TaggedStops

class Link(val source: String, val receiver: String)

val tables = HashMap<String, MutableMap<String, MutableSet<Link?>>>()
val links = mapOf("s" to listOf(Link("s", "a")))
val stops = TaggedStops<String, String, Link>(
    tableAt = { tables.getOrPut(it) { LinkedHashMap() } },
    readersOf = { links[it].orEmpty() },
    receiverOf = Link::receiver,
    sourceOf = Link::source,
)
stops.add("v", "s", null)
check(stops.trace(listOf("a"), { true }, {}).getValue("v").direct == setOf("s"))
```
