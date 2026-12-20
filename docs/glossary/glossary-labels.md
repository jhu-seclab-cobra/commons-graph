# Glossary — Labels

Labels: the markers that scope edge visibility, their two bounds, and the partial order over them.

---

## Labels

### `Label`
- **Definition:** An edge-visibility marker identified by a string.
- **Example:** `graph.addEdge("a", "b", "r", Label("ctx"))` → the edge `(a, b, r)` carries the label `ctx` and is visible to a query under `ctx` or under any label above `ctx`.
- **Source:** `poset/Label.kt` `Label`; `poset/PosetTrait.kt` `PosetTrait`

### Label hierarchy
- **Definition:** The partial order over the labels of a graph, kept as a directed acyclic graph whose edges are named parent links and queried for ancestors and comparability to decide edge visibility.
- **Example:** `poset.setParents(ctx, mapOf("call" to root))` → `root` is above `ctx`, so a query under `root` sees the edges that carry `ctx`.
- **Source:** `poset/IPoset.kt` `IPoset`; `poset/PosetDftImpl.kt` `PosetDftImpl`; `docs/spec-poset.md`; `poset/LabelResolution.kt` `resolveLabelIdOrBound`; `docs/spec-label-lookups.md`

### `Label.INFIMUM`
- **Is a:** `Label`
- **Definition:** The greatest lower bound of every Label hierarchy, below every other label: an edge that carries it is visible under every label, and a query under it sees only the edges that carry it.
- **Example:** `graph.addEdge("a", "b", "seed", Label.INFIMUM)` → the edge `(a, b, seed)` is visible to a query under `ctx` and under every other label.
- **Source:** `poset/Label.kt` `Label` `INFIMUM`; `poset/PosetDftImpl.kt` `PosetDftImpl` `compare`; `docs/model.md` Label, Edge Visibility Rule

### `Label.SUPREMUM`
- **Is a:** `Label`
- **Definition:** The least upper bound of every Label hierarchy, above every other label: a query under it applies no label filter and sees every edge, labeled or not.
- **Example:** `graph.getOutgoingEdges("a", Label.SUPREMUM)` → every outgoing edge of `a`.
- **Source:** `poset/Label.kt` `Label` `SUPREMUM`; `poset/PosetTrait.kt` `PosetTrait` `getOutgoingEdges`

## Label history

### Label collapse log
- **Definition:** A record of each label’s collapse parent and the parent’s collapse count at each collapse of the label.
- **Example:** `a` first collapses into `p` after two collapses of `p` → `parent(a) = p` and `link(a, 0) = 2`.
- **Source:** `poset/LabelCollapseLog.kt` `LabelCollapseLog`

### Counted label history
- **Definition:** A record of one fact’s labels and origins at their collapse counts and of the labels whose links to their parents no longer imply visibility.
- **Example:** `a` recorded at count `0` with `link(a, 0) = 2` and its parent link intact → the history reaches its parent at count `2`.
- **Source:** `poset/LabelHistory.kt` `LabelHistory`; `poset/LabelOwnEntry.kt` `LabelOwnEntry`; `poset/LabelOriginReads.kt` `LabelOriginReads`; `poset/FrozenAdoption.kt` `adoptFrozen`; `poset/CollapseCarriers.kt` `carriersSince`, `earlierArrivals`; `poset/CollapseViews.kt` `CollapseViews`, `resolveVisibleOrigins`

## Label assignment and lookup

### Derived label
- **Definition:** A label whose name combines a kind with a framed digest of a base label and caller-supplied text parts.
- **Example:** Kind `child`, base `a` and part `x` → a label with prefix `child_` determined by `a` and `x`.
- **Source:** `poset/DerivedLabel.kt` `derivedLabel`

### Label claim
- **Definition:** An assignment of parents to an unassigned child label or a check that its recorded base matches the requested base.
- **Example:** A child already has `base ↦ a` → a claim for base `a` retains its parents.
- **Source:** `poset/LabelClaim.kt` `claimChild`

### Parent claim poset
- **Definition:** A view of a Label hierarchy that permits the first assignment of parents and accepts only identical repeats.
- **Example:** A label has parents `{p ↦ a}` → assigning `{p ↦ b}` through the view fails.
- **Source:** `poset/ParentClaimPoset.kt` `ParentClaimPoset`

### Inheritance order
- **Definition:** The distinct sequence of a label, its ordinary ancestors in traversal order and the lower bound.
- **Example:** Label `a` with sole ordinary ancestor `b` → `a, b, Label.INFIMUM`.
- **Source:** `poset/InheritanceOrder.kt` `inheritanceOrder`

### Label chain index
- **Definition:** A mapping that finds the nearest recorded value for a key by following one named parent from the requested label.
- **Example:** `a` has parent `b` and only `b` records `k` → the lookup at `a` returns the value at `b`.
- **Source:** `poset/LabelChainIndex.kt` `LabelChainIndex`

### Single-label history
- **Definition:** A sequence of stored entries for one label in order from oldest to newest.
- **Example:** Entries `x` then `y` for `a` → the history of `a` has newest entry `y`.
- **Source:** `index/SingleLabelHistory.kt` `SingleLabelHistory`

### Label own entry
- **Definition:** A pair of collapse counts for a label at a fact’s first record and its latest own write, with the latter absent for promotion by removal alone.
- **Example:** First record at count `1` and latest own write at `3` → `LabelOwnEntry(1, 3)`.
- **Source:** `poset/LabelOwnEntry.kt` `LabelOwnEntry`

### Label origin reads
- **Definition:** Operations that recover the label and writer of an origin and produce an origin for the same writer at another label.
- **Example:** Origin `(a, w)` moved to `b` → the resulting origin has label `b` and writer `w`.
- **Source:** `poset/LabelOriginReads.kt` `LabelOriginReads`

## Selection by label

### Open region
- **Definition:** A set of members held under a header and label from the time a traversal enters the region until it leaves.
- **Example:** Opening `(h, a)` with members `{x, y}` → one region covers both `x` and `y`.
- **Source:** `poset/OpenRegions.kt` `OpenRegions`

### Layer precedence
- **Definition:** A selection rule that checks labels in order, preferring active matches for each label and suppressing frozen matches in contexts with active writes.
- **Example:** An Edge carries `a` in both layers → selection for `a` uses the Active layer.
- **Source:** `poset/LayerPrecedence.kt` `selectByLayer`

### Context rank
- **Definition:** A label’s rank retained when its context is the first seen for its declaration or has no declaration.
- **Example:** Contexts `x` and `y` for the same declaration occur at ranks `0` and `1` → the rank for `x` survives.
- **Source:** `poset/ContextRanks.kt` `nearestContextRanks`

### Boundary rank
- **Definition:** The first index in label order whose declaration matches the owner, or `Int.MAX_VALUE` when no match is available.
- **Example:** Labels `[a, b]` with only `b` declared by the owner → boundary rank `1`.
- **Source:** `poset/ContextRanks.kt` `boundaryRank`
