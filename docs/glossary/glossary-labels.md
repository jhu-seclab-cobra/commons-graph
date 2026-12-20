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
- **Source:** `poset/IPoset.kt` `IPoset`; `poset/PosetDftImpl.kt` `PosetDftImpl`; `docs/spec-poset.md`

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
- **Source:** `poset/LabelHistory.kt` `LabelHistory`; `poset/LabelOwnEntry.kt` `LabelOwnEntry`; `poset/LabelOriginReads.kt` `LabelOriginReads`
