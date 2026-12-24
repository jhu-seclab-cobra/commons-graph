# Carriers of a collapsing label

## Design Overview

Two public functions in the `commons-graph` module, package `edu.jhu.cobra.commons.graph.poset`, consume
[carrier visits](design-label.md#posettrait-label-filtered-graph-operations) without changing the label index.
The caller owns the cursor, arrival lookup and eligibility tests. See the [scan and walk](spec-collapse-carriers.md).

## Function Specifications

Code: `poset/CollapseCarriers.kt`

- `carriersSince(since, visitSince, eligible): Pair<List<E>, Long>` accepts a record cursor and a synchronous
  scan of one label. The scan takes the cursor and a visitor returning a nullable label and returns the final cursor.
  The result pairs eligible carriers in visit order with that cursor. Store it only after the call returns.
- `earlierArrivals(label, count, upTo, arrival, visit, eligible): Set<E>` reads the first `upTo` arrivals at the
  given count and follows their earlier arrivals. The lookup takes a label, count and zero-based index and returns
  a child label and count or null. The visitor scans a child label from the beginning. The result iterates in
  first-discovery order and excludes ineligible carriers.

## Exception / Error Types

A missing required arrival raises `IllegalStateException` with its index and label. A missing entry below that
prefix ends the corresponding child scan. Lookup, scan and predicate failures propagate.

## Caller Examples

With a graph, a log lookup and an edge predicate supplied by the caller, scan one label and then its earlier arrivals.

```kotlin
val (recent, next) = carriersSince<Edge>(
    cursor, { since, visit -> graph.visitLabeledEdgesSince(label, since, visit) }, ::eligible,
)
cursor = next
val earlier = earlierArrivals<Edge>(
    label, count, size, log::arrival,
    visit = { child, visit -> graph.visitLabeledEdgesSince(child, visit = visit) },
    eligible = ::eligible,
)
consume(recent, earlier)
```
