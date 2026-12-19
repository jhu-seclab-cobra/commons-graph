# Typed edge payloads

Functions: [design](design-typed-edge-payloads.md). They extend the typed insertion of [Typed edges](spec-typed-edges.md):
the Edge of a kind is looked up and added in one critical section, and a payload is written when the call added the
Edge or checked when the Edge existed.

## Typed get-or-add

### Problem

Given two Nodes, an edge type and the property that holds it, return the one Edge with the name of the type as tag
between the Nodes, typed, so that concurrent callers never see two such Edges.

### Steps

1. Enter one critical section of the Storage.
2. Look up the Edge `(from, to, tag)`, with `tag` the name of the edge type.
3. When absent, add it and set the edge type property. Leave the critical section and return the Edge.

### Invariants

- After the call exactly one Edge `(from, to, tag)` exists, and its edge type property holds the edge type.
- A repeated call adds no Edge and writes nothing.
- No Node type is read.

### Termination

One lookup and at most one addition.

### Complexity

Constant besides one Edge lookup and, for a new Edge, one Edge addition and one property write. One critical section.

## Insertion with a payload checked on reuse

### Problem

Given two typed Nodes, a kind, a payload writer and a payload check, return the one Edge of that kind between the
Nodes, so that its payload is written once by the call that added it and every later call fails when it wants another
payload, without writing.

### Steps

1. Read the type of `from` and compare it with `kind.fromType`; fail when they differ.
2. Read the type of `to` and compare it with `kind.toType`; fail when they differ.
3. Run `validate`; a failure ends the call.
4. Enter one critical section of the Storage. Look up the Edge `(from, to, tag)`, with `tag` the name of the edge
   type.
5. When absent, add it, set the edge type property and call `initialize` on it. When present, call `matches` on it.
6. Leave the critical section and return the Edge.

### Invariants

- Steps 1 to 3 write nothing; the first write of the call is in step 5.
- `initialize` runs exactly when the call added the Edge, and `matches` exactly when the Edge existed; one call never
  runs both.
- A `matches` that throws leaves the Edge and the Graph as they were before the call.
- After the call exactly one Edge `(from, to, tag)` exists.

### Termination

Two type reads, one call of `validate`, one lookup, at most one addition and one call of `initialize` or `matches`; a
lambda that does not return is the caller's.

### Complexity

Constant besides the cost of the two readers, `validate`, `initialize` or `matches`, one Edge lookup and, for a new
Edge, one Edge addition. One critical section; it adds no copy and no storage read.
