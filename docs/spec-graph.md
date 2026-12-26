# Algorithm Specifications

[Graph](glossary/glossary-graph.md#graph), [Node](glossary/glossary-graph.md#node) and [Edge](glossary/glossary-graph.md#edge) operations follow the [lifecycle](model.md#graph-lifecycle) and [shared Storage rules](model.md#graph--storage). [`Label`](glossary/glossary-labels.md#label) filtering follows the [visibility rule](model.md#edge-visibility-rule).

## Edge Lookup by Triple

### Problem

Given `(src, dst, tag)`, find the storage edge ID or determine it is absent. Correct when the returned ID matches the unique edge with the given triple.

### Steps

1. Look up `src` in node registry to get `srcStorageId`. If absent, return absent.
2. Look up `dst` to get `dstStorageId`. If absent, return absent.
3. For a simple-graph insertion, read the first row of the directed pair. Reject it if the graph's per-edge visibility declaration accepts it; if hidden, inspect only the remaining pair rows and reject on a visible row. Keep this check and insertion in the existing critical section.
4. Ask storage for the exact complete triple and return its first stored edge ID, or absent. Insertion creates a row only when that triple is absent; the visibility declaration does not alter structural triple identity.

### Invariants

- Graph edge identity remains the complete `(src, dst, tag)` triple.
- Storage creation and deletion update the triple access in the same guarded operation.

### Termination

One finite hash lookup in core storage; backend defaults scan the finite outgoing adjacency.

### Complexity

Assume expected constant-time hashing and membership for bounded keys. Add the cost of processing identifier and tag text, computing Tag groups, backend access and evaluating visibility when those costs vary.

- Indexed pair and triple lookups take expected O(1) time and auxiliary space for the first ID. A snapshot of P matching rows takes expected O(1 + P) time and space. A simple Graph checks the first pair row and needs the snapshot only if that row is hidden. Across n insertions with H rows in such snapshots the expected pair-check time is O(n + H).
- Indexed directional selection preserves full adjacency order. For M matching physical incidences, one Tag group costs expected O(1 + M) time and space. M counts both layers before removing tombstones and duplicate promotions. Merging G requested groups scans their heads for each match, taking O(1 + G + G × M) expected time and O(1 + G + M) space. Neither indexed selection scans unrelated groups.
- The [Storage defaults](design-storage-access.md#istorage) scan directional adjacency for groups and outgoing adjacency for pairs and triples. For degree D they take O(1 + D) time and up to O(1 + D) space including the adjacency snapshot. A first-ID scan needs O(1) additional space.
- For a bounded read, walk one group in the same order, skipping deleted IDs and repeated promotions. Apply endpoint registration, visibility and the caller's predicate before counting each result. Stop at the requested count or the end of the group. Each buffered addition has a fresh ID, so checking its final presence also accounts for later deletions. For K inspected incidences and L returned Edges, indexed time is expected O(1 + K) plus point lookups and predicate costs. Selection and its result use O(1 + L) space. Add the peak temporary space of point lookups and predicates, and up to O(K) new Edge cache entries. An Edge with registered endpoints can enter the cache before visibility and predicate checks, even when L is zero. A backend using the full selection pays its full cost.
- Core indexes retain O(V + E) structural entries for V Nodes and E physical Edges.

All mutable operations update membership under their existing lock; properties never change it.
Directional buckets retain primitive singleton IDs inline and grow arrays geometrically from the second ID.
Pair rows keep complete tags separate; deleting the first duplicate exposes the next visible row.
New IDs append in constant amortized time. Removal scans/shifts matching bucket IDs; reinserting a reverted ID can shift matching pair IDs. A cascade sums that work over its incident edges.

---

## BFS Traversal (Descendants / Ancestors)

### Problem

Given a start node, a direction (outgoing for descendants, incoming for ancestors), and an optional edge condition predicate, find all transitively reachable nodes. Output: sequence of reachable nodes excluding start. Correct when every reachable node appears exactly once.

### Steps

1. Initialize a visited set with the start node's storage ID.
2. Initialize a queue with the start node ID.
3. While queue is not empty:
   a. Dequeue a node ID.
   b. Read the graph's visible outgoing (or incoming) adjacency, which applies its per-edge visibility declaration after endpoint registration; the walk never includes a hidden shared-storage edge.
   c. For each edge, check the edge condition predicate. Skip if false.
   d. Resolve the opposite endpoint. Skip if not registered in this graph.
   e. On the first visit to the endpoint storage ID, mark it visited. For a first-match search, return it immediately if it matches. For a complete walk, append it to the result. Enqueue it to continue.
4. When the queue is empty, return the full result or report no match.

### Invariants

- Visited set contains every enqueued node's storage ID. No node enqueued twice.
- Only edges with both endpoints in this graph are traversed (edge isolation).

### Termination

Each node enqueued at most once (visited set guard). Terminates in at most `|V|` iterations.

### Complexity

- For V discovered Nodes and E incident Edges read, time is O(V + E) plus predicate and backend costs. Count the complete adjacency of each expanded Node, including the last one before a match. The queue, visited set and full result use O(V) space, plus one adjacency snapshot at a time.

---

## Label Visibility Filtering

### Problem

Given input Edges and a query label `by`, return all input Edges for `SUPREMUM`, including unlabeled ones. Otherwise return exactly those with a label `l` such that `by == l` or `by > l`.

### Steps

1. If `by` is `SUPREMUM`, return the input sequence immediately.
2. For each edge in the input sequence:
   a. Retrieve the edge's label set.
   b. Include the edge iff at least one label `l` satisfies `by == l` or `by > l` in the poset.
3. Edges with no labels: excluded by every label filter except `SUPREMUM`.

### Invariants

- An input Edge passes exactly when `by` is `SUPREMUM` or covers at least one of its labels. Covered labels never shadow one another.

### Termination

Input edge sequence is finite. Per edge, label set is finite. Ancestor lookup terminates (DAG). Each edge processed once.

### Complexity

- For E input Edges, at most L labels per Edge and comparison cost A, filtering takes O(1 + E × (1 + L × A)) time plus label reads. The bypass takes O(1 + E) time. Streaming needs O(1) extra space beyond the input, current label set and [hierarchy queries](spec-poset.md#complexity).

---

## Ownership Persistence (Mark / Rebuild)

### Problem

Multiple graph instances may share one storage. A graph records in storage that it owns a node at the moment it takes the node, so a fresh instance restores only its own nodes, whatever the other graphs have written. Correct when rebuild restores exactly the nodes this graph added or claimed.

### Steps — Mark

Add a node:

1. Write the node ID property and the owners property, the set holding this graph's ID, in the one storage call that creates the row.
2. Register the node in this graph's registry.

Claim a node:

1. For a bound Node or a bare identity, compare its [Storage origin](glossary/glossary-storage.md#storage-origin) with that of the Graph's Storage by reference. Reject the claim if the references differ. If the ID is registered, require the registered row and return the registered Node.
2. On first claim, check whether the requested row exists. If absent, raise `EntityNotExistException` with the requested row number and register nothing. For a bare identity, then require the stored ID to match.
3. Read the owners property of the row, using the empty set if absent. If this Graph's ID is missing, add it and write back.
4. Register the Node in this Graph's registry.

### Steps — Rebuild

1. Start with empty registries when constructing the Graph inside the Storage critical section.
2. Visit the supplied import rows first, if any. Then enumerate Storage once, skipping rows already registered. At each visit:
   a. Read the owners property. Skip unless it holds this Graph's ID.
   b. Read the Node ID property. Skip if absent.
   c. Register the node in this graph's registry.

### Invariants

- Once add or claim returns, the owners property of the row holds this graph's ID, until a revert undoes the claim together with the registry entry. The set only grows; no graph removes its ID.
- A claim of a node whose owners property already holds this graph's ID writes nothing.
- Rebuild restores exactly the nodes whose owners property holds this graph's ID. A row with no owners property belongs to no graph.

### Termination

Mark takes a constant number of storage calls. Rebuild visits the finite import list and enumerates Storage once.

### Complexity

- Add writes one extra owner property in the row-creation call. Each claim makes one Storage origin comparison in O(1) time and space. A first claim of either a bound Node or a bare identity makes one existence query. Only a bare identity reads the stored ID once if the row exists. A successful first claim reads one owner property and writes it at most once. A repeat makes no existence, ID or owner query. A typed claim also reads the type once and writes it at most once on first registration, then only reads it on a repeat. An absent owner requires a single ordered copy of G existing members into the new row value, costing O(G + 1) time and space plus backend property access. Testing membership reuses the graph’s immutable name.
- Rebuild visits I import entries, examines S Storage Nodes and registers R owned Nodes. Let T include ID enumeration, property reads, owner tests and text processing, and B their peak temporary space. Expected time is O(1 + I + S + R + T) with amortized hash insertion. Auxiliary space is O(1 + B) excluding the rebuilt registry, which uses O(R) entries.
