# Typed edges

Types and functions: [design](design-typed-edges.md). The functions add and query Edges whose end Nodes and edge type
the caller names. A Node type is the name that a caller's reader returns for the Node; an edge type is an
`IEntity.Type` stored in a property of the Edge and as its tag.
For an existing Edge, [`requireTypedEdge`](spec-typed-edge-check.md) checks its type and both endpoints against a `TypedEdgeKind` without writing.

## Insertion of a typed Edge with a payload

### Problem

Given two Nodes, a kind (end types, edge type), a payload check and a payload writer, return the one Edge of that kind
between the Nodes with the payload written, so that a failed check leaves the Graph unchanged and concurrent callers
never see two Edges of one kind between the same Nodes.

### Steps

1. Read the type of `from` and compare it with `kind.fromType`; fail when they differ.
2. Read the type of `to` and compare it with `kind.toType`; fail when they differ.
3. Run `validate`; a failure ends the call.
4. Enter one critical section of the Storage. Look up the Edge `(from, to, tag)` with `tag` the name of the edge type;
   when absent, add it and set the edge type property.
5. Call `record` on the Edge. Leave the critical section and return the Edge.

`raiseProperty`, called from `record`: read the stored value `s`; when `order.compare(s, value) < 0`, write `value`.

### Invariants

- Steps 1 to 3 write nothing. Insertion can first write in step 4. On reuse, `record` can first write in step 5.
- The call sets the type only on insertion. Require a matching type on reuse and a `record` callback that preserves it.
- A repeated call adds no Edge and calls `record` again on the same Edge.
- Under `raiseProperty` the stored value never ranks lower after a call than before it.

### Termination

Two type reads, one call of `validate`, one lookup, at most one addition and one call of `record`; a lambda that does
not return is the caller's.

### Complexity

Constant besides the cost of the two readers, `validate`, `record`, one Edge lookup and, for a new Edge, one Edge
addition. One critical section; it nests with the sections that the called operations open and adds no copy and no
storage read.

## Children over one edge type

### Problem

Return the children of a typed Node reached over Edges of one edge type.

### Steps

1. Read the type of `of`; fail when it differs from `ofType`.
2. Return `getChildren(of.id)` with the condition that `edgeTypeProperty` of the Edge equals `edgeType`.

### Invariants

- A child reached only over an Edge of another edge type is absent; a child appears once per Edge of the wanted type.

### Termination

One finite pass over the outgoing Edges of `of`.

### Complexity

O(d) edge-type reads for `d` the number of outgoing Edges, plus one type read.

## Selected targets and sources

### Problem

Given a selection `select(id, label)` of the outgoing Edges of a Node under a label, answer the destinations of the
Edges selected for a Node (`getSelectedTargets`) and the sources whose selection holds a given incoming Edge
(`getSelectedSources`).

### Steps

`getSelectedTargets`:

1. Read the type of `of`; fail when it differs from `ofType`.
2. Call `select(of.id, label)` once. For each returned Edge in order, read the Node of its destination; fail with
   "Dangling edge to <id>" when there is none. Add the Node to an insertion-ordered set.

`getSelectedSources`:

1. Read the type of `of`; fail when it differs from `ofType`.
2. In one critical section: take the incoming Edges of `of` whose edge type is `edgeType`, in storage order.
3. Under `Label.SUPREMUM` keep each of them. Under another label keep an Edge `e` when `select(e.src, label)` returns an
   Edge with the storage ID of `e`.
4. Read the source Node of each kept Edge; skip a source that is no Node. Return them in the order of step 2.

### Invariants

- The targets repeat no Node and keep the selection order of their first Edge.
- Under `Label.SUPREMUM` the sources are those of every incoming Edge of the type, and `select` is not called.
- The sources repeat a Node once per kept Edge; two Edges from one source give it twice.

### Termination

Each step passes over a finite Edge list once.

### Complexity

With `m` the number of Edges `select` returns: `getSelectedTargets` is O(m) node reads plus one `select`.
`getSelectedSources` scans all incoming Edges. For each matching type outside `Label.SUPREMUM`, charge one `select` call and its scan up to a match or exhaustion. Only `getSelectedSources` encloses selection in the critical section. Avoid taking locks in the opposite order inside `select`.
