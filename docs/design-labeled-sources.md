# Labeled Sources Design

## Design Overview

- **Classes:** None. One public top-level function in `edu.jhu.cobra.commons.graph`, in the file `LabeledSources.kt`:
  `labeledSources`.
- **Relationships:** Calls neither a graph, a storage nor a critical section: the caller passes the incoming
  [Edges](glossary/glossary-graph.md#edge) of one [Node](glossary/glossary-graph.md#node) and two lambdas that read an
  Edge.
- **Abstract:** None.
- **Exceptions:** None of its own; whatever a lambda throws.
- **Dependency roles:** Helper.

The function names no type of any application. It lists, for the incoming Edges of one Node, each source of an Edge
with each [Label](glossary/glossary-labels.md#label) that the Edge carries. It resolves the source of an Edge once, even
when the Edge carries several labels, and it returns a list, so that a caller that reads the Edges under a critical
section holds no lazy read after the section ends. Resolving a source (for example, loading the Node of an
identifier) and reading the labels stay with the caller, which knows its Edge type and what a missing source means.
Steps and bounds: [Labeled sources](spec-labeled-sources.md).

## Function Specifications

### `labeledSources(edges, resolve, labels)`

Code: `LabeledSources.kt`

- **Visibility:** Public top-level function; `E`, `S` and `L` are any types.
- **Responsibility:** List the pairs of a source and a label of a sequence of Edges, resolving the source once per Edge.
- **Behavior:** For each Edge in order, call `resolve` once and then `labels` once, and add one pair for each label in
  the order `labels` lists them.
- **Input:** `edges`, read once; `resolve`, the source of an Edge; `labels`, the labels of an Edge.
- **Output:** A list of pairs in the order of the Edges, and of the labels within an Edge; an Edge with no label adds
  none.
- **Errors:** An exception of `resolve` or `labels` reaches the caller unchanged; the pairs read so far are dropped.
- **Verification:** `LabeledSourcesTest` checks several Edges with several labels, an Edge with no label, the call
  order of `resolve` and the failure of `resolve`.

## Caller Example

```kotlin
import edu.jhu.cobra.commons.graph.labeledSources

// The (source, label) pairs of the "uses" Edges that end at `target`, read under the caller's own lock.
val pairs = graph.storage.criticalSection {
    labeledSources(
        edges = graph.getIncomingEdges(target.id, "uses"),
        resolve = { checkNotNull(graph.getNode(it.srcNid)) { "Dangling edge from ${it.srcNid}" } },
        labels = { it.labels },
    )
}
```
