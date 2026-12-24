# Views during a run of collapses

## Design Overview

The `commons-graph` module exposes `CollapseViews` and `resolveVisibleOrigins` in
`edu.jhu.cobra.commons.graph.poset`. They read [counted histories](design-label-history.md).
The caller chooses records, serializes access, owns transactions and supplies storage operations.
[Replay and repair](spec-collapse-views.md) specify the reuse and ordering rules.

## Class / Type Specifications

### `public class CollapseViews<R, K, I : Any, O, W>`

Code: `poset/CollapseViews.kt`

Create one instance per run. Do not discard log links made during the run. Constructor inputs are as follows.

| Inputs | Contract |
| --- | --- |
| `log`, `root`, `appendLink` | Read counts and links and append a label, parent and run root to the same log. The root never collapses. |
| `idOf`, `entriesOf` | Read the stable key K and immutable label history of record R. |
| `indexOf`, `undone`, `storedOrigins` | Read index I, its cumulative undo count and the recorded counts of origins O. |
| `visibleOrigins`, `frontWriters` | Apply the caller's origin reads to a history and log. Supply a fresh mutable map of mutable writer sets. |
| `writersAt`, `contains`, `origin` | Read writers W at a label and count, test a stored label and writer, and construct O from them. |

Private label views retain entries, visible labels and front labels. Private origin views retain the index,
undo count, implied origins and front writers. Pending arrivals retain moved records and link counts per label.

- `takeArrivals(label, records): Int` adds pending records to the supplied mutable set and consumes the label's
  arrivals. The result counts links, including links sharing records.
- `append(label, parent, count, records, changed): Unit` moves the ordered selection at the current count,
  adds gains to the caller's list, appends the link and retains arrivals below the root.
- `heal(record, label, publish): Unit` accepts a carrier on first use of the label. The callback receives the
  previous and updated histories for a repair.

## Function Specifications

`LabelCollapseLog.resolveVisibleOrigins(stored, labels, entries, visibleOrigins, build): CountedHistory<O>`
takes a counted history, readers for its labels and entries, a projection using the caller's origin reads
and a builder from ordered counts. It returns the input by identity while no supplied label has collapsed,
otherwise a history of visible origins at count zero.

## Exception / Error Types

Failures of reads, projections, publication and log updates propagate. A failed log append adds no arrival.
The caller discards the run if a failure invalidates its views.

## Caller Examples

With record and index accessors supplied by the caller, collect arrivals before appending a selected collapse.

```kotlin
val views = CollapseViews(
    log, root, ::idOf, ::entriesOf, ::indexOf, ::undone, ::storedOrigins,
    ::visibleOrigins, ::frontWriters, ::writersAt, ::contains, ::origin, log::append,
)
val links = views.takeArrivals(label, records)
if (links > 0 || records.isNotEmpty()) views.append(label, parent, count, records, changed)
if (first) views.heal(record, label) { old, new -> publish(record, old, new) }
```

Read a history with the same projection.

```kotlin
val history = log.resolveVisibleOrigins(stored, ::labels, ::entries, ::visibleOrigins) { CountedHistory.from(it) }
consume(history)
```
