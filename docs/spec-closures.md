# Closures

Declarations: [closures design](design-closures.md). The functions operate on items linked through a caller function and require no Graph or Storage instance.

## Closure with a caller-owned seen set

### Problem

From several seed items, find every item reachable through a neighbor function, each once, in the order first reached, and record the keys in a set that later calls share. Start rule: the seeds are reached first, in the given order.

### Steps

1. For each seed in order: when the key of the seed is not in `seen`, add it, give the seed to `visit` and append it to the queue.
2. While the queue is not empty: call `cancel`, remove the oldest item and read its neighbors.
3. For each neighbor in the order given, do as step 1 for a seed.

### Invariants

- A key enters `seen` at most once per call, and an item is given to `visit` exactly when its key enters.
- An item is expanded once, when its turn in the queue comes; the items given to `visit` are in the order of the queue.
- `visit` of an item runs before `neighbors` of it, and `cancel` runs before `neighbors` of each item.
- A key that was in `seen` before the call is neither visited nor expanded, so the closure of a later call excludes the items of the earlier calls.

### Termination

Each item enters the queue at most once because its key enters `seen` once; a finite structure has finitely many keys. The call ends when the queue is empty.

### Complexity

Expected time O(S + N + E) for S seed occurrences including repeats and already seen seeds, N new items and E neighbors read, with one `cancel` and one `neighbors` call per new item and one set insertion per neighbor read; space O(N) for the queue. For the neighbors `1 → 3`, `2 → 3`, `3 → 4`, `4 → 1`, the seeds `1, 1, 2` give `1, 2, 3, 4`, and a second call with seed `2` on the same set gives nothing.

## Walk over members with leaves

### Problem

From several roots, visit each vertex once, and give the vertices that have no members to a caller function. A vertex is identified for the visit by its key; the identity of the value a leaf stands for belongs to the caller. Start rule: the roots are pushed in order.

### Steps

1. Push each root on the stack in order.
2. While the stack is not empty, pop the newest vertex. When its key is in the visited set, go to step 2. Otherwise add the key.
3. Read the members of the vertex. When there are none, give the vertex to `leaf` and go to step 2.
4. Push each member in the order given and go to step 2.

### Invariants

- `members` runs once per distinct key, and a leaf is a vertex that was expanded and had no members.
- The vertex pushed last is expanded first. The order of the leaves is therefore the order of the pushes read backward, and a caller that wants the order of its listing lists the members reversed.
- A leaf is given to `leaf` once per distinct key; two keys that stand for one value both reach it.

### Termination

Each key is expanded once and each expansion pushes finitely many members, so the stack empties on a finite structure; a cycle of members ends at the first repeated key.

### Complexity

For R root occurrences, V distinct keys and M listed members, expected time and space are O(R + V + M). Read `members` once per distinct key. For the members `1 → 2, 3, 4` and the root `1`, the leaves are `4, 3, 2`.

## Backward search with a cache

### Problem

For a start key, decide whether a key that `matches` accepts can be reached by following predecessors, and keep every answer found for the next search. Start rule: the start is expanded first and never tested.

### Steps

1. When `cache` holds the start key, return its answer.
2. Record the start in the parent map with no parent and append it to the queue.
3. While the queue is not empty and no match is found, remove the oldest key and read its predecessors.
4. Skip predecessors already in the parent map. For each new predecessor, record the removed key as its parent. Use its cached answer when present, otherwise call `matches`. On `true`, consume the rest of the current iterator without further key tests and stop expanding. Skip cached `false` answers and queue uncached nonmatches.
5. With a match, store `true` under the match and each parent back to the start. Without one, store `false` under every key in the parent map. Return whether a match was found.

### Invariants

- A key is expanded at most once per search, and `matches` runs at most once per key and never for a key with a cached answer or for the start.
- A successful search caches the matching predecessor itself as true. A fresh search starting there skips its own test, so reuse requires compatible start and predecessor semantics. An exhausted search caches `false` for every key reached.
- A key stored under `false` is not expanded by any later search that shares the cache, so the searches that find no match expand a key once in total.

### Termination

The parent map holds each key once and a finite structure has finitely many keys, so every search ends.

### Complexity

Time O(K + P) for K keys reached and P predecessors read; space O(K) for the parent map and the queue. For the predecessors `1 ← 2, 3`, `2 ← 4`, `3 ← 4`, `4 ← 5` and a match at `4`, a search from `1` stores `true` under `1`, `2` and `4` and leaves `3` unstored.
