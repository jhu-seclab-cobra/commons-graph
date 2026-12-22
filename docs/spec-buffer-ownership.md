# Buffer Ownership Specification

Declarations: [Buffer ownership design](design-buffer-ownership.md).

## Nested Owner

### Problem

Given a scope over an `InterpretationStorage`, split the writes of a body into runs by owner so that a nested owner's writes are in buffers of its own, the invoker continues after the nested owner, and a nested owner that throws drops its writes except those another retained write names.

### Precondition

Calls obey the single-writer thread discipline of the storage. `startBody` precedes `nested`, and the run `nested` ends is open.

### Steps

`nested(owner, body)`:

1. Let `invoker` be the writer and `first` the length of `runs`.
2. End the open run (commit it). Set the writer to `owner`. Open a run: it joins `runs` with `owner`.
3. Call `body`.
4. When `body` returned: commit the open run.
5. When `body` threw: discard the open run. Let `ended` be the runs of `owner` among `runs[first..]` other than the discarded one. When `ended` is not empty, call `retireWithRoots(ended, [])`; its result is the kept set. Remove from `runs[first..]` every run of `owner` not in the kept set.
6. Set the writer to `invoker`. Open a run: it joins the body runs when `invoker` is null and `runs` with `invoker` otherwise. Propagate the exception of step 5, if any.

### Invariants

- At most one run is open. Every run is opened inside the buffer that was innermost when the scope started.
- After `nested` the writer is the invoker, on return and on a throw alike.
- A run of `owner` stays in `runs` after a throw only when the retirement kept it. The retirement keeps a node a run of `owner` allocated when a write outside the retired runs, such as one of a nested owner that returned, names it.
- The runs of the invoker and of other owners already in `runs` before `first` are not visited.

### Termination

One call of `body`; at most one `retireWithRoots` call and one pass over `runs[first..]` per throw.

### Complexity

O(1) per run opened or committed. A throw costs O(r) for the r runs added since `first`, plus the retirement.

### Edge cases

- A throw with no other run of `owner` calls no retirement.
- A nested owner started inside `body` that returned keeps its run in `runs` under its own handle, so a throw of `owner` leaves it.
- `endRun` with no open run throws `IllegalStateException`.

## Retirement Call

### Problem

Retire a list of buffers under explicit roots and report which of them the retirement kept.

### Steps

1. Compute `roots = retirementRoots(dropped, explicit, edges)`.
2. Convert the list returned by `retire(dropped, roots)` to a hash set of released buffers.
3. Return `dropped` without the released buffers, in order.

### Invariants

One `retirementRoots` call and one `retire` call; the result is a sub-list of `dropped`.

### Complexity

O(d) beyond the two calls, for d buffers in `dropped`.

## Publication Guard

### Problem

Tell a caller whether it may still discard the buffer whose writes it is publishing, when the publication does not complete.

### Steps

`publish(isUnapplied, publish)`:

1. Set `canDiscard` to false.
2. Call `publish`.
3. When `publish` throws `MergeConflictException`: set `canDiscard` to `isUnapplied()` and rethrow.
4. When `publish` throws anything else, rethrow; `canDiscard` stays false.

### Invariants

- `canDiscard` is false while `publish` runs, and after a normal return.
- After a conflict `canDiscard` equals what `isUnapplied` returned: true only when the caller shows that no write of the publication reached the storage.
- A caller that resets `canDiscard` to true does so by assignment, outside `publish`.

### Complexity

O(1) beyond `publish` and, on a conflict, one `isUnapplied` call.

## Side Run

With no run open, `keepSideIfSupplied(tag, body)` opens a side buffer as the open run and calls `body`. If the buffer supplied the returned Node, compute `tag(node)`, commit the buffer and append a run with that tag and no owner. Otherwise discard the buffer. Return the same Node. If `body` or `tag` throws, propagate the exception and leave the run open for `discardOpen`.

`keep(buffer)` appends a run with no owner and no tag. `discardOpen` discards the open run if there is one. Each operation takes O(1) time beyond the callbacks and Storage operations.
