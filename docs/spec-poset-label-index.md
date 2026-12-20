# Algorithm Specification — Label Carrier Index (label → edges)

The index maps each [`Label`](glossary/glossary-labels.md#label) to candidate [Edges](glossary/glossary-graph.md#edge) under the [registration rules](model.md#graph--storage) and [revert invariants](model.md#invariants).

## Problem

Find direct carriers of `L`, then optionally replace it or copy it to another label on selected Edges. Test membership in `indexed(e)`, the carrier view. Assign only to `stored(e)`, the writable set. The [label views](design-label.md#abcedgelabels-abcedgestoredlabels-and-abcedgeindexedlabels) can differ. A label present only in `indexed(e)` can select an Edge without becoming part of a stored assignment. A cursor limits repeated copies to candidates recorded since the previous copy.

## State

- `candidates(L)`: a set of edges per label, keyed by each edge's storage ID
  (`model.md`, Edge identity at storage level). Superset of the current
  carriers of `L`; entries are only added, except edges that no longer exist.
  Each entry holds the number of its latest record, and the entries of one
  label are ordered by that number.
- `count`: the number of records taken so far.
- `built`: whether the index has taken its initial scan.

Every step below — build, record with its label assignment, query, and each
relabel or copy — executes atomically with respect to every other operation
on the graph's storage.

## Steps — Build (before the first label operation on the graph)

1. For every enumerated Edge `e`, record it under each label in `indexed(e)` without writing the Edge.
2. Set `built`.

## Steps — Record

1. Increment `count`.
2. Replace any entry for this storage ID in the label's candidate set and place the new entry last with number `count`.

Before assigning labels, build if needed. After writing `stored(e)`, record each assigned label. Removing a label leaves its candidate set unchanged.

## Steps — Query `carriers(L)`

1. Build when not `built`.
2. For each `e ∈ candidates(L)`: when `e`'s storage ID no longer exists in
   storage, drop it from `candidates(L)`; otherwise return `e` when both
   endpoints belong to the graph and `L ∈ indexed(e)`. A candidate whose
   endpoints the graph does not own stays, so a later claim makes it eligible.

## Steps — Restore (storage revert)

1. Inside the storage critical section, if the storage is a `ContentStorage` with an interpretation view, open one `withRestoredEdges(ids)` scope for the remaining steps. Otherwise use ordinary reads.
2. When not `built`, return without resolving any IDs. The first build reads the final storage.
3. Resolve each ID once. During retirement the scope lets the resolver read the structure of a held Edge and the index read its labels. For each Edge `e` the Graph resolves after [registry repair](design-graph.md#abcmultiplegraph), record it under every label in `indexed(e)` without writing the Edge.

## Steps — Relabel `from → to` on edges satisfying `cond`

1. `from == to` is a no-op.
2. For each `e ∈ carriers(from)` with `cond(e)`: `stored(e) := stored(e) − {from} ∪ {to}`;
   record `e` under `to`.

## Steps — Copy `from → to` after cursor `s` on edges satisfying `cond`

1. Build when not `built`. `from == to` changes no edge; return `count`.
2. For each entry of `candidates(from)` from the last back to the first,
   stop at the first entry numbered `s` or less; check each edge `e` visited
   as Query step 2 does with `L = from`.
3. For each `e` the check returns with `to ∉ stored(e)` and `cond(e)`:
   `stored(e) := stored(e) ∪ {to}`; record `e` under `to`.
4. Return `count`. A caller passes it as `s` to its next copy of `from`.

No label is removed and no edge is created. An edge that a copy visited is
visited again only after a new record under `from`, by a label assignment
through the trait or by a revert that restores it (Restore). A later loss of
`to`, a `cond` that later holds, or an endpoint the graph claims later does
not bring it back by itself; a caller that needs those cases copies from
`s = 0`.

## Edge cases

- An edge deleted and re-added under the same `(src, dst, tag)` receives a new
  storage ID; the old entry drops at the next query and the new one is a
  separate candidate.
- Two concurrent label assignments on one edge serialize; neither is lost.

## Invariants

- Completeness: every edge currently carrying `L` is in `candidates(L)`,
  provided every label assignment after the build goes through the trait.
- A revert can expose an edge again after a query dropped it, or after a build
  that ran while it was hidden. The notice names every restored edge and
  Restore re-records its labels, so completeness holds across a revert.
- Dropping a nonexistent edge is safe: storage IDs are not reused between clear calls, and the graph is discarded after clear.
- `carriers(L)` contains exactly the stored candidates whose endpoints are registered and whose `indexed(e)` contains `L`.
- Every edge that still exists and was recorded under `L` after record `s`
  is an entry of `candidates(L)` numbered above `s`, and those entries are
  the last ones: a record moves its entry last with the highest number.

## Termination

Build visits each edge and each of its labels once. Query, relabel and copy
iterate a snapshot of `candidates(L)` taken at their start, so records made
during a relabel or a copy (`to` may equal a later `from` in the caller) never
extend the iteration.

## Preconditions

- Label assignments go through the owning graph's trait operations. Writes
  through the generic property API, through storage directly, or through
  another graph instance over the same storage are not recorded.
- `IStorage.clear()` resets storage IDs; a graph whose storage was cleared is
  not reused.

## Complexity

- Build once per Graph on first use. For E physical Edges examined and I indexed label occurrences on enumerated Edges, expected index work is O(1 + E + I) with O(1 + E) temporary snapshot space. Restoring R supplied IDs with J indexed occurrences takes O(1 + R + J) expected work and O(1 + R) temporary space.
- Recording takes expected amortized O(1) time. Each distinct (label, Edge storage ID) pair has at most one entry. For D distinct pairs recorded since construction, retained index space is O(1 + D), including empty buckets and capacity after deletions.
- After build, query and relabel examine C candidates, including Edges that lost the label, Edges with unregistered endpoints and deleted Edges awaiting removal. Copy examines only the C entries whose latest record exceeds the cursor. Passing the returned cursor to the next copy visits each record at most once.
- Expected time is O(1 + C + T) and peak temporary space is O(1 + C + B) for the candidate and carrier snapshots. T and B are the total time and peak workspace for Storage access, label sets, endpoint checks and predicates. Add those variable costs to build and restore as well.

Rationale: [concept](concept.md#label-carrier-queries).
