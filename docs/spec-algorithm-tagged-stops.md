# Tagged Stops

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[tagged stops design](design-algorithm-tagged-stops.md). The class operates on positions linked by readers the caller
supplies; it requires no Graph or Storage instance.

## Storing a stop

### Problem

A value stops at a position either directly or because another position delivered it. Store each stop once per
(value, position, tag), and when a position first holds a value, deliver it to the readers of that position, so each
receiver holds the value with the reader as the tag. Start rule: a direct stop has the tag null.

### Steps

1. Queue the pair (`at`, `tag`).
2. While the queue is not empty, remove the pair at its front as (`position`, `by`).
3. Take the tag set of the value in the table of `position`, creating an empty one when absent. Let `first` be
   whether it is empty.
4. When `by` is already in the tag set, go to step 2. Otherwise add `by` to it.
5. When `first` holds, queue for each reader of `position` the pair (receiver of the reader, the reader). Go to
   step 2.

### Invariants

- A tag set never holds a tag twice, so a pair that is stored again stops the delivery that produced it.
- The delivery of a value from a position happens when its tag set first becomes non-empty, once per position and
  value, whatever tags follow.
- The tag of a delivered stop is the reader that delivered it, so a null tag appears only for a stop that the caller
  stored directly.
- Readers added after a first stop get no delivery for it; the caller delivers the stops its source already holds
  when it adds the reader.

### Termination

Each pair (position, tag) is stored once per value and each queued pair either stores a new tag or ends; a finite
set of positions and readers gives finitely many new pairs, so a cycle of readers ends at its first repeated pair.

### Complexity

Time O(1) per queued pair plus one `readersOf` call per first stop; at most one pair per reader of each position a
value reaches. For a position `s` with the readers `s -> a` and `a -> c`, one stop of `v` at `s` stores `v` at
`s` with the tag null, at `a` with the reader `s -> a`, and at `c` with the reader `a -> c`.

## Tracing the stops back

### Problem

Given root positions and a test on values, find for each accepted value stopped at a root the positions its tags lead
back to, the positions where it stopped directly and the readers it was delivered through. Start rule: the roots'
own tables list the values the trace starts from.

### Steps

1. For each root in order, and each value in its table that the test accepts, queue (value, root).
2. While the queue is not empty, run the cancellation check and remove the pair at its front.
3. Take the trace of the value, creating it when absent. When it holds the position, go to step 2; otherwise add the
   position.
4. For each tag of the value at the position: a null tag adds the position to the direct stops; any other tag adds
   the reader to the readers and queues (value, source of the reader).
5. When the queue is empty, return the traces.

### Invariants

- A (value, position) pair is expanded once, so each tag of a value at a position is read once per value.
- The cancellation check runs once per queued pair, including a pair dropped at step 3.
- A trace holds a reader only when the reader's tag is stored at a position the trace visited, which `add` put there
  by delivering over that reader.
- The direct stops keep the order they were found; a value with no direct stop leading to a root has an empty
  direct set.

### Termination

The pairs are drawn from the finite stored tag sets and each pair is expanded once.

### Complexity

Count R root occurrences and B root table entries examined. Expected work is O(R + B + P + T), with O(P + T + Q) space including peak queue Q. Here P counts visited pairs and T counts tags read. For the stops in the example above and the root `c`, `v` visits `c`, `a` and `s`, reads the readers `a -> c` and
`s -> a`, and has the direct stop `s`.
