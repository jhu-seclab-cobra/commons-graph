# Adopting a frozen row

## Design Overview

The public function in `commons-graph`, package `edu.jhu.cobra.commons.graph.poset`, uses
[LabelHistory and LabelCollapseLog](design-label-history.md) for both rows of one edge.
The caller reads the two layers and supplies the origin representation and storage operations.
[Adoption steps](spec-frozen-adoption.md) define the two independent sources of change.

## Function Specifications

Code: `poset/FrozenAdoption.kt`

`LabelHistory<O>.adoptFrozen(active, log, label, parent, count, write, originChains, writerOf, record): Boolean`
takes the frozen history as receiver, the active history, their log, the collapsing label, its parent and its
current count. Both rows must exist. The caller supplies these operations.

- `write(LabelHistory<O>)` publishes the updated active history and its stored labels.
- `originChains()` returns the frozen origin and reached label/count pairs in traversal order.
  Supply an empty list for a row without origins.
- `writerOf(O)` gives the writer key. `record(W)` records that writer under the parent and reports a change.

The result covers both a published history and any changed recording. The function appends no link.

## Exception / Error Types

Log and callback failures propagate. The caller owns the transaction containing the writes.

## Caller Examples

With both histories and the frozen origins already available, collect newly recorded writers under the parent.

```kotlin
val writers = byLabel.getOrPut(parent) { linkedSetOf() }
val changed = frozen.adoptFrozen(
    active, log, label, parent, count,
    write = { updated -> active = updated },
    originChains = { frozen.originChains(log, reads) },
    writerOf = reads::writerOf,
    record = writers::add,
)
if (changed) publish(active, writers)
```
