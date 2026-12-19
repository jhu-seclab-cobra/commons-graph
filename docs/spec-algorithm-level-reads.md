# Level reads

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types: [level reads design](design-algorithm-level-reads.md). The algorithm takes its candidates, groups and batch read from caller functions; it requires no Graph or Storage instance.

## Problem

Input: a list of inputs, a set of groups already read, a function giving the candidates of a frontier, a function giving the group of a candidate, an eligibility test and a function that reads a batch of candidates and gives the next frontier. Effect: each group is read through at most one candidate, the first eligible candidate of the group in expansion order, and the read of a level is one call of the batch function.

A candidate stands for its group: candidates of one group are copies of one thing, so reading one is reading all. A group is used up by its first candidate, eligible or not; a later candidate of the group is never asked about. A candidate with no group is not read.

## Steps

1. Take the inputs as the frontier.
2. While the frontier is not empty, create an empty batch and expand the frontier into candidates.
3. For each candidate in order, take its group and skip the candidate when it has none. Add the group to the seen set; skip the candidate when the group was already in the set.
4. Ask the eligibility test and add the candidate to the batch when it holds.
5. When the batch is empty, stop. Otherwise read the batch; the result is the next frontier. Go to step 2.

## Invariants

- A group is added to the seen set before the eligibility test, so each group is tested once and read at most once across the levels and across the calls that share the set.
- The eligibility test runs only for a group new to the seen set, so the group test runs first.
- The batch holds at most one candidate of each group, in expansion order.
- One batch is read per nonempty level and none for an empty one.

## Termination

A level reads a candidate only for a group new to the seen set. A finite structure has finitely many groups, and a level without a new group has an empty batch and ends the loop.

## Complexity

C is the number of candidates expanded over all levels and L the number of levels. Hash operations are expected constant time. Time O(C) plus the work of the caller functions; at most one group call, one seen-set insertion and one eligibility call per candidate, and at most L batch reads. For inputs `a1, a2` of one group and an ineligible `a1`, the level reads nothing and ends: `a1` used up its group.
