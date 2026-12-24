# Loop Record Design

## Design Overview

- **Classes:** `LoopRecord<N>`, `LoopBinding<N>` and `BackEdgeValue<N>` (data classes), `LoopRecordCodec` (object), and the extension `mapNodes`.
- **Relationships:** `LoopRecordCodec` translates a `LoopRecord<NodeID>` to a `ListVal` and back. `mapNodes` changes the node type of a record, for example from `NodeID` to an acquired node of a Graph.
- **Abstract:** None. The data classes are final and the codec is an object.
- **Exceptions:** `LoopRecordCodec.decode` raises `IllegalStateException` for a malformed list.
- **Dependency roles:** Data holders: `LoopRecord`, `LoopBinding`, `BackEdgeValue`. Helper without state: `LoopRecordCodec`, `mapNodes`. `Label` names the label of an arrival, `NodeID` the stored form of a node, and `ListVal`, `StrVal` of commons-value the stored list.

The declarations live in `edu.jhu.cobra.commons.graph.record` in the core `commons-graph` module. A loop record holds, for
one loop entry, one `LoopBinding` per binding: the binding, its path, the values the binding has on the entry edges, and
the value it has on each back-edge arrival. The library does not read or write a Graph or a Storage instance: a caller
stores the encoded list, for example as a property value of a node, and checks that the identifiers exist. Algorithm
steps and bounds: [Loop record](spec-loop-record.md).

## Class / Type Specifications

### `LoopRecord<out N>(bindings: List<LoopBinding<N>>)`

Code: `record/LoopRecord.kt`

- **Visibility:** Public data class.
- **Responsibility:** Hold the bindings of one loop entry in the order the producer wrote them.
- **State:** The immutable list `bindings`. `N` is a node identifier in the stored form or an acquired node.
- **Lifetime:** A value; it has no identity of its own.

### `LoopBinding<out N>(binding, path, entryValues, backEdges)`

- **Visibility:** Public data class.
- **Responsibility:** Hold the values of one binding. `entryValues` keeps order and repeated values; it is not required to be non-empty by the type. `backEdges` holds one `BackEdgeValue` per arrival in arrival order.

### `BackEdgeValue<out N>(source: N, label: Label, value: N)`

- **Visibility:** Public data class.
- **Responsibility:** Hold the value of a binding on one back-edge arrival, the node the back edge leaves and the label the arrival carries.

## Function Specifications

### `LoopRecord<N>.mapNodes(transform: (N) -> R): LoopRecord<R>`

- **Visibility:** Public extension.
- **Responsibility:** Change the node representation of a record.
- **Behavior:** Applies `transform` to the binding, the path, each entry value, each source and each arrival value, and keeps the order of the bindings, entry values and back edges, the labels and repeated values. `transform` is called once per occurrence, in record order.
- **Input:** A record and a transform. **Output:** A new record. **Errors:** None of its own; an exception of `transform` propagates.
- **Verification:** `LoopRecordCodecTest` covers the kept order, labels and repeated values.

### `LoopRecordCodec.encode(record: LoopRecord<NodeID>): ListVal`

Code: `record/LoopRecordCodec.kt`

- **Visibility:** Public.
- **Responsibility:** Translate a record to its stored form.
- **Behavior:** Writes `[[binding ID, path ID, [entry value ID, ...], [[source ID, label core, value ID], ...]], ...]` with one element per binding, in the order of the record, and keeps repeated entry values. An empty record gives an empty list.
- **Output:** The list. **Errors:** None.
- **Verification:** `LoopRecordCodecTest` covers the positional form with repeated entry values and several back edges, and the empty record.

### `LoopRecordCodec.decode(stored: ListVal): LoopRecord<NodeID>`

- **Visibility:** Public.
- **Responsibility:** Translate a stored list back to a record, the exact inverse of `encode`.
- **Behavior:** Reads each binding as a list of four elements and each arrival as a list of three; identifiers and label cores are text values. It does not look up any node.
- **Errors:** `IllegalStateException` with the message `Malformed loop record element: <value>` for a binding that is no list of four elements, an entry list or arrival list that is no list, or an arrival that is no list of three elements; with the message `Malformed loop record text: <value>` for an identifier or label core that is no text value.
- **Verification:** `LoopRecordCodecTest` covers the wrong size, a value that is no list and a field that is no text.

## Exception / Error Types

No type is introduced; the codec raises the Kotlin `IllegalStateException` through `check`.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.record.BackEdgeValue
import edu.jhu.cobra.commons.graph.record.LoopBinding
import edu.jhu.cobra.commons.graph.record.LoopRecord
import edu.jhu.cobra.commons.graph.record.LoopRecordCodec
import edu.jhu.cobra.commons.graph.record.mapNodes

val record = LoopRecord(
    listOf(
        LoopBinding(
            binding = "b1",
            path = "p1",
            entryValues = listOf("v1", "v2", "v1"),
            backEdges = listOf(BackEdgeValue("s1", Label("outer"), "w1")),
        )
    )
)
val stored = LoopRecordCodec.encode(record) // a ListVal a caller writes into a property
check(LoopRecordCodec.decode(stored) == record)
val upper = record.mapNodes { it.uppercase() }
check(upper.bindings.single().entryValues == listOf("V1", "V2", "V1"))
```
