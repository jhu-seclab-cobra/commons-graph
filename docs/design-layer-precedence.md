# Layer Precedence Design

## Design Overview

- **Classes:** `OpenRegions<H, N>` holds the open regions of one traversal.
- **Relationships:** `OpenRegions.coverageFor` reads the regions it holds and the ancestors a caller function gives.
- **Abstract:** None.
- **Exceptions:** None.
- **Dependency roles:** `Label` names the label of a region and of a read; the caller supplies the ancestors of a label and the members of a key.

The declaration lives in `edu.jhu.cobra.commons.graph.poset` in the core `commons-graph` module, in the file `OpenRegions.kt`. It names no record, key or member type: the header type `H`, the member type `N` and the key type `K` are type parameters. Steps and bounds: [Layer precedence](spec-layer-precedence.md).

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
