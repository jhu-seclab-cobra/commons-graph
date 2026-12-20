# Minimum counts by key

## Problem

For each requested key, find the smallest count recorded in any source map. Return exactly those keys in the supplied order. Absence contributes no count.

## Steps

1. Sort the requested keys once using the supplied order, preserving input order among ties.
2. Start an empty ordered map. For each sorted key, start with no minimum.
3. Visit every source once for this key. Skip a missing entry. Keep the first count found and replace it whenever a smaller count appears.
4. If no count was found, fail with the key. Otherwise store the minimum under the key.
5. Return the ordered map.

An empty request yields an empty map even with no sources. A nonempty request with no sources fails on the first sorted key. Zero and negative counts participate in the same comparison as positive counts.

## Invariants

- After each source the minimum is absent exactly when no visited source contains the current key.
- Every completed key has its least recorded count. Repeated keys keep their first position.

## Termination

The finite sort ends before the scan. Each of the finite number of requested keys consumes one finite pass over the sources.

## Complexity

For K requested keys and S sources, sorting takes O(K log(K + 1)) comparisons. The scan makes K × S lookups on success. With bounded comparisons and expected constant-time map operations, total expected time is O(1 + K log(K + 1) + K × S) and space is O(1 + K) including the result. The scan copies no source map and keeps no list of counts.
