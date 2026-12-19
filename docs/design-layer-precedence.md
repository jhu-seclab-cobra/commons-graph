# Layer Precedence Design

## Design Overview

- **Classes:** `OpenRegions<H, N>` holds the open regions of one traversal. `selectByLayer` is a function.
- **Relationships:** `OpenRegions.coverageFor` reads the regions it holds and the ancestors a caller function gives. `selectByLayer` reads the labels of each edge in the active layer and, when it needs them, in the frozen layer; it reuses `writtenContexts` of [Ranked selection](design-ranked-selection.md) for the contexts the active layer wrote.
- **Abstract:** None.
- **Exceptions:** None.
- **Dependency roles:** `Label` names the label of a region, of a read and of an edge; `StorageLayer` names the layer of a selection; the caller supplies the ancestors of a label, the members of a key, the labels of an edge in each layer and the context of a label.

The declarations live in `edu.jhu.cobra.commons.graph.poset` in the core `commons-graph` module, in the files `OpenRegions.kt` and `LayerPrecedence.kt`. They name no record, key, edge or member type: those are type parameters. Steps and bounds: [Layer precedence](spec-layer-precedence.md).

## Class Specifications

### `OpenRegions<H, N>`

- **Visibility:** Public class; the holder takes no lock and belongs to one traversal.
- **Responsibility:** Hold the regions a traversal has open, each under a header and a label with the members it covers, and tell which keys a region visible to a read covers.
- **Cost:** `open` and `close` are one hash operation each; the holder keeps one set reference per region.

### `open(header: H, label: Label, members: Set<N>)` and `close(header: H, label: Label)`

- **Visibility:** Public.
- **Behavior:** `open` holds the region and replaces one held under the same header and label; `close` drops it and does nothing when it is not held.
- **Verification:** `OpenRegionsTest` covers a closed region.

### `coverageFor(readLabel, ancestorsOf, membersOf): ((K) -> Boolean)?`

- **Visibility:** Public `inline`; `membersOf` is `noinline` because the returned test keeps it.
- **Responsibility:** Give the test that tells whether a key has all its members inside one region visible to a read under `readLabel`.
- **Behavior:** A region is visible when it is open under `readLabel` or under an ancestor that `ancestorsOf` gives. The result is null when no region is visible. The test is false for a key whose members are empty, and true when one visible region holds every member.
- **Cost:** No work when no region is open. `ancestorsOf` runs at most once per call, only when a region is open under another label than `readLabel`. The test is allocated only when a region is visible; one test call reads `membersOf` once.
- **Verification:** `OpenRegionsTest` covers an inherited region, a key with a member outside, a key with none, no region, one ancestor read for several regions and no ancestor read for a region of the read label.

### `selectByLayer(edges, labels, active, frozen, contextOf, selected): T?`

- **Visibility:** Public `inline`.
- **Responsibility:** Choose, among the edges of one key, the edges of the first label that selects any, reading the active layer before the frozen layer.
- **Behavior:** For each label of `labels` in order: when an edge holds it among its active labels, `selected(edges, label, StorageLayer.ACTIVE)` is the result, with the edges that hold it in input order. Otherwise, when no active label of any edge has the same context as the label, the edges that hold it among their frozen labels give `selected(edges, label, StorageLayer.FROZEN)`. A label whose context an active label wrote is skipped in the frozen layer. The result is null when no label selects, and for no edge.
- **Output:** The result of `selected`; the function decodes nothing and builds no result of its own.
- **Cost:** `active` runs once per edge. `contextOf` runs once per active label, at the first label that reaches the frozen test, and once per label that reaches it. `frozen` runs once per edge, at the first label that passes that test. A search answered in the active layer reads neither. One list per layer holds the labels of the edges, and a selection allocates its list of edges only when it is not empty.
- **Verification:** `LayerPrecedenceTest` covers an active label over a nearer frozen label with no frozen read, a skipped frozen label of a written context, a frozen label of an unwritten context with one frozen read per edge, and no selection.

## Exception / Error Types

The declaration introduces no exception type.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.poset.IPoset
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.OpenRegions

// Tell whether a key of shared storage cells lies inside a loop that is open under the read label or an ancestor of it.
class Cells(val ids: List<String>)

fun insideOpenLoop(loops: OpenRegions<String, String>, poset: IPoset, read: Label): ((Cells) -> Boolean)? =
    loops.coverageFor(read, poset::getAncestors) { it.ids }
```

```kotlin
import edu.jhu.cobra.commons.graph.poset.Label
import edu.jhu.cobra.commons.graph.poset.selectByLayer
import edu.jhu.cobra.commons.graph.storage.StorageLayer

// The routes of one call site that the nearest inherited label selects, with the layer they were read from.
class Route(val activeLabels: Set<Label>, val frozenLabels: Set<Label>)

fun chosen(routes: List<Route>, inherited: List<Label>, contextOf: (Label) -> Label): Pair<List<Route>, StorageLayer>? =
    selectByLayer(routes, inherited, { it.activeLabels }, { it.frozenLabels }, contextOf) { held, _, layer ->
        held to layer
    }
```
