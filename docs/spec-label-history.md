# Counted Label History

Declarations and types: [counted label history design](design-label-history.md). All operations read only `LabelHistory`, `LabelCollapseLog`, and `LabelOriginReads`; they require no Graph, `IPoset`, or Storage instance.

## Problem

A fact is written under [`Label`](glossary/glossary-labels.md#label) values that later collapse into parent labels. Storing every implied parent on every fact copies labels per collapse; instead, the collapse log records each collapse link `(label, k) -> (parent(label), link(label, k))`, and each fact keeps only:

- `own`: own labels with their first and latest own-write collapse counts (`LabelOwnEntry`);
- `cuts`: labels whose implication of their parent was cut by a removal;
- `origins`: caller origins paired with the collapse count of their label when recorded.

Given a `LabelHistory` and a `LabelCollapseLog`, compute the reached `(label, count)` pairs, visible labels, origin chains, visible origins, front labels/writers, and immutable updates for write, remove, and heal.

## Link Step

For a `(label, k)` pair, `next(log, label, k)` returns:

1. `null` if `label in cuts`;
2. otherwise `(parent, parentCount)` if `parent = log.parent(label)` is non-null and `parentCount = log.link(label, k)` is non-null;
3. otherwise `null`.

## Steps — Reach and Visible Labels

### `reach(log)`

1. Initialize an empty map `reached: Label -> TreeSet<Int>` and a FIFO queue `work`.
2. For each `(label, entry)` in `own`, enqueue `(label, entry.first)` and, if `entry.latest != null`, enqueue `(label, entry.latest)`.
3. While `work` is non-empty, dequeue `(label, k)`. Insert `k` into `reached[label]`. If `k` was newly added, compute `next(log, label, k)` and enqueue it when non-null.
4. Return `reached`.

### `visible(log)`

1. If `cuts` is empty and no `(label, entry)` in `own` has `log.link(label, entry.first) != null` or (`entry.latest != null` and `log.link(label, entry.latest) != null`), return `own.keys` without running `reach`.
2. Otherwise return `reach(log).keys`.

## Steps — Origin Chains and Visible Origins

### `originChains(log, originReads)`

1. Start an empty result list.
2. For each `(origin, count)` in `origins`, set `at = (originReads.labelOf(origin), count)`.
3. While `at != null`, append `(origin, at)` and advance `at = next(log, at.first, at.second)`.
4. Return the list.

### `visibleOrigins(log, originReads)`

1. Map each `(origin, (label, _))` of `originChains(log, originReads)` to `originReads.atLabel(origin, label)` into a `LinkedHashSet` and return it.

## Steps — Write, Remove, and Heal

### `write(log, label)`

1. Require `label !in cuts`, raising `IllegalArgumentException` otherwise.
2. Read `now = log.count(label)`.
3. Return a copy with `own[label] = LabelOwnEntry(own[label]?.first ?: now, now)`.

### `remove(log, removed)`

1. Compute `reached = reach(log)`. Require `at = reached[removed]` to be non-null (`IllegalArgumentException` otherwise).
2. Copy `cuts` to `newCuts`. For every `(label, counts)` in `reached`, if `log.parent(label) == removed` and some `k in counts` has `next(log, label, k) != null`, add `label` to `newCuts`. Remove `removed` from `newCuts`.
3. Copy `own` to `newOwn` and remove `removed`.
4. Let `parent = log.parent(removed)`. Among `k in at` with `next(log, removed, k) = (parent, parentCount)`, if a minimum `parentCount` exists, set `newOwn[parent]` to `prior.copy(first = min(prior.first, parentCount))` when `prior = newOwn[parent]` exists, or `LabelOwnEntry(parentCount, null)` otherwise.
5. If `newOwn` is empty, return `null`; otherwise return `LabelHistory(newOwn, newCuts, origins)`.

### `heal(log, label)`

1. Read `parent = log.parent(label)` and `vis = visible(log)`.
2. If `parent == null`, `label !in vis`, or `parent in vis`, return `this`.
3. Otherwise read `now = log.count(parent)` and return a copy with `own[parent] = LabelOwnEntry(now, now)`.

## Steps — Front Queries

### `frontLabels(log)`

1. From `reach(log)`, collect into a `HashSet` each `label` where `label !in cuts` and `log.count(label) in counts`.

### `frontWriters(log, originReads)`

1. Initialize an empty map `writers: Label -> MutableSet<W>`.
2. For each `(origin, (label, k))` in `originChains(log, originReads)`, if `label !in cuts` and `k == log.count(label)`, add `originReads.writerOf(origin)` to `writers.getOrPut(label) { HashSet() }`.
3. Return `writers`.

## Invariants

- Immutability: `write`, `remove`, and `heal` never mutate the receiver's maps or sets; `origins` passes through unchanged.
- Uncut visibility: a label reached at count `k` implies `parent(label)` at `link(label, k)` whenever `label !in cuts` and that link exists.
- Cut isolation: a label in `cuts` implies no parent in `reach`, `originChains`, `frontLabels`, or `frontWriters`.
- Removal preservation: removing a visible label preserves every label strictly above it by promoting its parent at the minimum linked count, and cuts every child whose collapse had implied the removed label.
- Unlinked fast path: when `cuts` is empty and no own count links on, `visible(log)` performs no graph traversal and allocates no `reach` structures.

## Termination

The collapse parent relation is finite and acyclic (each collapse moves from a child label strictly upward toward a root with `parent == null`). `reach` inserts each `(label, k)` pair into `reached[label]` at most once before calling `next`, so the queue drains after visiting at most the finite number of reachable `(label, k)` pairs. Each origin chain in `originChains` follows `next` strictly upward and terminates in at most the parent chain depth.

## Complexity

Let `P` be the number of reachable `(label, k)` pairs across `L` reached labels, `M = |own|`, `C` be the maximum distinct counts reached on one label, and `D` be the sum of chain lengths across `origins`.

- `reach(log)` takes O(M + P log(C + 1)) expected time, including chains with one count per Label. It calls `next` P times and uses O(P) space.
- `visible(log)`: O(M) time and zero traversal when unlinked; otherwise same as `reach(log)`.
- `originChains(log, originReads)` and `visibleOrigins(log, originReads)`: O(D) time and O(D) space.
- `write(log, label)`: O(M) copy of `own` and one `count` call.
- `remove(log, removed)` takes O(M + P log(C + 1) + |cuts|) expected time.
- `heal(log, label)`: one `visible(log)` call plus O(M) copy when healing.
- `frontLabels(log)`: same as `reach(log)` plus O(L log C). `frontWriters(log, originReads)`: O(D) time.
