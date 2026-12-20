# Loopless path search

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[loopless path search design](design-algorithm-loopless-paths.md). The search works on finite adjacency lists chosen
by the caller; it requires no Graph or Storage instance.

## Meaning of the terms

A loopless path from the start is a list of edges in which the first edge leaves the start, each edge leaves the node
the previous one enters, and no node, the start included, is entered or left twice. Its length is its edge count.

The tie order puts a shorter path first and, among paths of equal length, the path whose first differing edge has the
lower rank first. Two distinct paths of equal length always differ in some edge, and their first differing edges leave
the same node, so ranks of one node decide.

A set of paths is fixed by a prefix, a list of excluded edges and looplessness over the prefix: its members start with
the prefix, take none of the excluded edges right after it and visit no node of the prefix again. A spur search finds
the shortest member of a set that comes first in tie order, or none when the set is empty.

## Spur search

### Problem

Given a prefix and the edges excluded after it, return the set with its shortest member that comes first in tie
order, or nothing when no member exists. The set is part of the loopless paths from the start to a target, in the
method of the k shortest loopless paths [@yen_finding_1971] with the partition of [@lawler_procedure_1972].

### Steps

1. Call `onSpurSearch`.
2. Collect the nodes of the prefix and the start. Run a breadth-first search backward from the target through
   `sources`, never entering a collected node, and record for each node reached the edge count of its shortest path to
   the target; a node not reached has none.
3. Take the node the prefix ends at, or the start for an empty prefix. Among its out-edges that are not excluded and
   enter a node with a distance, choose the one whose target is nearest and, among equal distances, the lowest rank.
   With none, return nothing.
4. From the entered node, until the target is entered, take the first edge in rank order whose target is one edge
   nearer to the target.
5. Return the set with the prefix, the excluded edges and the prefix followed by the edges of steps 3 and 4.

### Invariants

- A node not collected is reached by the backward search only through nodes outside the prefix, so no node of the
  prefix recurs on the path of step 4.
- A node of distance d has an out-edge to a node of distance d - 1, so step 4 never fails.
- Each step of step 4 lowers the distance by one, so the returned path is shortest among the members.
- The first edge in rank order at each step makes the returned path first in tie order among the shortest.

### Termination

The breadth-first search enters each node once. Step 4 takes at most as many edges as the distance of the first node.

### Complexity

O(V + E) for V nodes and E edges for the backward search and for step 4, which scans the out-edges of each node at
most once, plus O(KΔ) to test the out-edges of the prefix end against up to K excluded edges, for Δ the maximum
out-degree.

## Search for one target

### Problem

Given a target and a count of extra paths, return the shortest loopless path from the start to the target, if one
exists, and up to the count more loopless paths in tie order, together with the sets that remain.

### Steps

1. Run a spur search with an empty prefix and no excluded edge; its set is the only open set. With none, return no
   path and no set.
2. While fewer than `extraPaths + 1` paths are kept, take the open set whose shortest member is first in tie order;
   stop when no set is open. Keep that member and remove the set from the open sets.
3. Partition the removed set: let `n` be the length of its prefix and `p` its shortest member. One set has the same
   prefix and the excluded edges plus edge `n` of `p`. For each `i` after `n` up to the length of `p`, one set has
   the first `i` edges of `p` as prefix and edge `i` of `p` as the only excluded edge. Run a spur search for each of
   these sets and add each non-empty result to the open sets; then return to step 2.
4. Return the kept paths in the order kept and the open sets in the order added.

### Invariants

- The open sets and the kept paths together hold every loopless path to the target exactly once: the sets of step 3
  split the members of the removed set other than `p` by their first edge that differs from `p`.
- The kept paths are in tie order, since the shortest member of a set is never earlier than the member kept before it.
- `onSpurSearch` runs once per spur search: one for step 1 and one for each set of step 3.

### Termination

Each pass of step 2 keeps one path, and the number of loopless paths is finite.

### Complexity

For K = `extraPaths + 1` and L the number of edges on the longest kept path, at most 1 + KL spur searches run, since
each kept path adds at most L sets. The cost is at most (1 + KL) times the cost of a spur search; selecting the first
open set scans the open sets once per kept path. For the graph `0 → 1 → 2` with target 2 and no extra path, three
spur searches run (the initial one, the set without the first edge and the set that follows it one edge further), the
path is `0 → 1 → 2` and no set stays open.
