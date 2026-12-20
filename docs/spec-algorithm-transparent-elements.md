# Expansion by key

## Problem

Given a finite list, replace each element selected by a predicate with the elements of its expansion.
If any element was selected, keep only the first element of each key in the resulting order.
Otherwise return the original list, including duplicates.
The [function contract](design-algorithm-transparent-elements.md) defines the caller's role.

## Steps

1. Read the input in order. Test each occurrence once.
2. At the first selected occurrence, start a new list with the preceding elements in order.
3. Append each selected occurrence's expansion in order. Append each later unselected occurrence itself.
4. If no occurrence was selected, return the input. Otherwise scan the new list in order and return the
   elements whose keys have not appeared earlier.

An empty input stays empty. Even an empty expansion triggers the key check.
With input `[a, a, b]` and only `b` selected, replacing `b` by an empty list leaves one `a`.

## Invariants

- Until the first replacement there is no new list and no key has been read.
- After each replacement the new list represents the processed prefix with all replacements in position.
- The predicate never examines an element supplied by an expansion in the same call.
- The first occurrence of a key in the expanded list determines the element retained for that key.

## Termination

The input and each expansion are finite. A caller that invokes the operation recursively must ensure
that each chain of expansions ends.

## Complexity

For N input elements and M elements supplied by expansions, the predicate runs N times and each selected
occurrence expands once. With constant expected hash operations the time is O(N + M) plus the callbacks.
Space is O(1) with no replacement and O(N + M) otherwise, excluding the caller's work.
