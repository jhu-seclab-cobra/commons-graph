# Pending Annotation Design

## Design Overview

- **Classes:** `PendingAnnotation<N, A>` in `PendingAnnotation.kt`, with its nested value class `Saved`; one public
  inline function `writeAnnotatedEdge` in `AnnotatedEdgeWrite.kt`. Both are in `edu.jhu.cobra.commons.graph`, beside
  `EdgeRemoval.kt`.
- **Relationships:** The two do not call each other. A caller takes the annotation of the source from the holder,
  looks the [Edge](glossary/glossary-graph.md#edge) up in its own graph, and passes both to `writeAnnotatedEdge`.
- **Abstract:** None.
- **Exceptions:** None of their own; whatever a lambda throws.
- **Dependency roles:** Helper. The holder keeps one value; the function reads no graph and no storage.

A pending annotation is a value a construction sets before it adds the Edges of one source and that the first Edge
write from that source takes: the construction says "the next Edge leaving this Node carries this value", and the
Edge write that follows carries it out. The two declarations name no type of any application: the annotation is any
non-null type, the source is any type with a key, and the Edge is any type the caller's lambdas accept. The holder
exists because the take must be exact (only the source the annotation was set for takes it, and it is taken once),
and the write exists because a second write of an existing Edge must reconcile with the annotation instead of
adding one. Steps and bounds: [Pending annotation](spec-pending-annotation.md).

## Class Specifications

### `PendingAnnotation<N, A : Any>(keyOf: (N) -> Any)`

Code: `PendingAnnotation.kt`

- **Visibility:** Public final class; `keyOf` is the identity of a source, so equal keys mean one source.
- **Responsibility:** Hold at most one annotation with the key of its source.
- **Behavior:** `start(source, annotation)` holds the annotation and replaces any held one; `clear()` drops it;
  `take(source)` returns the annotation and drops it when the held key equals `keyOf(source)`, otherwise returns null
  and keeps it; `save()` returns the held annotation with its key, or null; `restore(saved)` holds `saved`, where
  null drops the held one.
- **Input:** One source and one annotation for `start`; one source for `take`.
- **Output:** `take` returns the annotation or null; `save` returns a `Saved` or null.
- **Errors:** None of its own. The class is not thread-safe.
- **Verification:** `PendingAnnotationTest` checks a take that matches and one that does not, the replacement by a
  second start, `clear`, and `save` with `restore`.

### `PendingAnnotation.Saved<out T>`

- **Visibility:** Public final class with an internal constructor and internal properties: a caller keeps and returns
  it but reads nothing from it.
- **Responsibility:** Carry a held annotation and its source key out of the holder and back, so that a nested
  construction restores the state of the enclosing one.
- **Behavior:** Immutable; a `Saved` taken by `save()` stays valid after later `start`, `take` and `clear` calls.

## Function Specifications

### `writeAnnotatedEdge(existing, annotation, insert, stamp, combine)`

Code: `AnnotatedEdgeWrite.kt`

- **Visibility:** Public inline top-level function.
- **Responsibility:** Write one Edge that may already exist, with the annotation the next write carries.
- **Behavior:** With `existing == null`, call `insert` once and, when `annotation != null`, call `stamp` with the new
  Edge; with `existing != null` and an annotation, call `combine`; with `existing != null` and no annotation, call
  nothing.
- **Input:** `existing`, the Edge the caller found or null; `annotation`, the value `take` returned or null; the three
  lambdas.
- **Output:** None; the lambdas change the graph.
- **Errors:** None of its own.
- **Verification:** `PendingAnnotationTest` checks an insertion with and without an annotation, and a combine and
  a write with no annotation on an existing Edge.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.PendingAnnotation
import edu.jhu.cobra.commons.graph.writeAnnotatedEdge

val pending = PendingAnnotation<Node, Sign>(keyOf = { it.id })

fun connect(from: Node, to: Node) {
    val sign = pending.take(from)
    writeAnnotatedEdge(
        existing = graph.getEdge(from, to),
        annotation = sign,
        insert = { graph.addEdge(from, to) },
        stamp = { edge, value -> edge.sign = value },
        combine = { edge, value -> if (edge.sign != value) edge.sign = Sign.NONE },
    )
}

pending.start(branchNode, Sign.TRUE) // the next Edge that leaves branchNode carries TRUE
```
