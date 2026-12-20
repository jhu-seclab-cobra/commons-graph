# Carriers of a collapsing label

## Carriers since a cursor

### Problem

Given a cursor for one [Label](glossary/glossary-labels.md#label), a scan and an eligibility test,
return eligible carriers in scan order and the cursor at completion. The
[label index](spec-poset-label-index.md) verifies carriers under the [visibility rule](model.md#edge-visibility-rule).

### Steps

1. Start an empty list. Ask the index to visit carriers since the input cursor, zero for the first scan.
2. Test each visited carrier once. Append it if eligible. Request no change to its labels.
3. After the visit returns, return the list and the resulting cursor together, even for an empty list.
   A failed scan returns neither.

### Invariants

- The list contains the eligible subsequence of the visited prefix.
- The caller's cursor remains unchanged during the visit.

### Termination

The scan consumes a finite snapshot of candidates.

### Complexity

For v visits and e eligible carriers the scan adds O(v + 1) time and O(e + 1) space with constant-time tests.

## Carriers of earlier arrivals

### Problem

Given a label and count, the size of the required prefix of arrivals, an arrival lookup and a carrier visit,
return eligible carriers in breadth-first discovery order without duplicates.

### Steps

1. Enqueue the required arrivals in index order, starting at zero. Fail on a missing entry.
   A prefix of length zero yields an empty result.
2. Remove the first pair from the queue. Skip it if visited. Otherwise mark it visited.
3. Visit every carrier of its label from cursor zero. Insert each eligible carrier into an ordered set.
4. Enqueue that pair's arrivals in index order until the first absent entry.
5. Repeat from step 2 until the queue is empty. Return the ordered set.

### Invariants

- Counts distinguish separate arrivals at one label. Only the first removal of each pair expands it.
- A repeated carrier retains its first position, including when two different pairs reach it.

### Termination

Each distinct pair in the finite log enqueues its finite list at most once. Duplicate removals enqueue nothing.

### Complexity

For a enqueued arrivals, p distinct pairs, v carrier visits and e distinct eligible carriers,
expected time is O(1 + a + p + v) for constant-time lookup, hashing and filtering plus the index scan costs.
Space is O(1 + a + p + e) including the queue, visited pairs and result.
