# Edge removal

Function: [design](design-edge-removal.md). It removes the Edges of one sequence that a test accepts, from a snapshot of
the accepted Edges.

## Snapshot removal

### Problem

Given the Edges of one Node (read by the caller from a live adjacency), a test of an Edge and the removal of an Edge,
remove every Edge the test accepts, so that no removal changes which Edges are removed.

### Steps

`removeEdges(edges, matches, remove)`:

1. Let `selected` be an empty list.
2. For each Edge `e` of `edges` in order, append `e` to `selected` when `matches(e)` is true.
3. For each Edge `e` of `selected` in order, call `remove(e)`.

### Invariants

- `matches` is called once per Edge of `edges`, and only in step 2; `remove` is called once per accepted Edge, and only
  in step 3.
- Every removal runs after every test, so a `remove` that changes the adjacency behind `edges` neither skips an
  accepted Edge nor repeats one, and a statement after the call sees every accepted Edge removed.
- The removals run in the order of `edges`.

### Termination

One pass over `edges` and one pass over `selected`; the function terminates when `edges` is finite and the lambdas
return.

### Complexity

Linear in the Edges of `edges`: one test per Edge, one removal per accepted Edge, and one list of the accepted Edges.
The function enters no critical section, so a caller that needs the read, the removals and a following addition to be
one step calls it inside its own.
