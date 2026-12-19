# Source Key Index Algorithm

Types and operations: [Source key index design](design-source-key-index.md). The function builds a mutable map from each
eligible record key to the insertion-ordered set of sources whose outgoing records carry that key.

## Build Index

### Problem

Given a finite iterable `sources`, a record producer `outgoing(s)` returning a finite sequence for each source `s`, and
a key selector `keyIfEligible(r)` returning either a non-null key `k` or `null`, build a mutable map `index` such that:

- `k` is in `index` if and only if some `s` in `sources` has a record `r` in `outgoing(s)` with `keyIfEligible(r) == k`.
- `index[k]` holds each such `s` once, ordered by the first source in `sources` that produced an eligible record for `k`.

### Precondition

`sources` and each `outgoing(s)` sequence are finite. Keys `K` have stable `equals` and `hashCode`. Neither `outgoing`
nor `keyIfEligible` mutates `sources`.

### Steps

State: empty `index = HashMap<K, MutableSet<S>>()`.

1. For each `s` in `sources` in iteration order:
   a. Obtain `seq = outgoing(s)`.
   b. For each `r` in `seq` in iteration order:
      - Compute `k = keyIfEligible(r)`.
      - If `k != null`, add `s` to `index.getOrPut(k, ::LinkedHashSet)`.
2. Return `index`.

### Invariants

- `outgoing` is called once per element of `sources` in the order of `sources`.
- `keyIfEligible` is called once per record yielded by `outgoing(s)` in sequence order.
- A source with no eligible record adds no key to `index`.
- A source yielding multiple eligible records with the same key `k` appears once in `index[k]`.
- Every set in `index` is a nonempty `LinkedHashSet` owned by the caller alongside `index`.

### Termination

`sources` is finite and each `outgoing(s)` sequence is finite, so both loops visit each item once and terminate.

### Complexity

With `N` sources and `E` total records across all `outgoing(s)` sequences, under constant expected hash cost:

- Time is `O(N + E)` plus `N` calls to `outgoing` and `E` calls to `keyIfEligible`.
- Auxiliary space is `O(D + M)` where `D` is the number of distinct eligible keys and `M` is the number of distinct
  `(key, source)` pairs; neither `sources` nor any record sequence is copied.

### Edge Cases

- Empty `sources` or sources with empty `outgoing` sequences return an empty mutable map.
- When `keyIfEligible` returns `null` for every record, the returned map is empty.
- Repeated keys for the same source keep the source's first-seen position in that key's set.
