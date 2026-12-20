# Folding versions

## Problem

For a finite graph of versions and a possibly absent start, combine the values of reached versions
in first-pop order from an initial result. A join supplies arrivals, and a version supplying a value
may continue to a previous version. Include the prior result once at the end exactly when a path
reaches an absent version. See the [function contract](design-algorithm-version-fold.md).

## Steps

1. Push the start, set the result to the initial result and start with an empty set of seen versions.
2. While the stack has entries, pop the last entry.
   1. Skip a repeated entry. Record a new entry as seen, including an absent entry.
   2. Skip an absent entry. Visit each new present version.
   3. For a join, push its arrivals in the supplied order.
   4. Otherwise, push the previous version only if requested, even when that version is absent.
      Combine the result on the left with the returned value on the right before the next pop.
3. If the absent entry was seen, read the prior result and combine it on the right. Return the result.

An absent start combines the initial and prior results. An empty join ends a path without requesting
the prior result. Stopping one path leaves the other pending entries intact.

## Invariants

- Each present version is visited at its first pop, so the last arrival takes precedence over earlier arrivals.
- The result before step 3 is the left fold of exactly the values returned so far.
- The absent entry is in the seen set exactly when a processed path reached the start of the history.

## Termination

Each distinct version can add entries only once. Each visit supplies a finite list or at most one previous
version. This bounds the number of pops even on a cycle.

## Complexity

For V visited versions and E arrival occurrences, expected time is O(1 + V + E) with constant-time hashing
and equality, excluding caller work. The seen set and stack take O(1 + V + E) space. Each returned value
requires one combination and the prior result requires at most one more.
