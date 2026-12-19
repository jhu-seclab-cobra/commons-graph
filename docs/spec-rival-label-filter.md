# Rival label filter

Declaration: [rival label filter design](design-rival-label-filter.md). The function operates on caller keys and labels and requires no Graph or Storage instance.

## Testing for rival-only labels

### Problem

Given an ordered list of keys and a three-valued classification `(key, label) -> Boolean?` (`true` for own, `false` for rival, `null` for unclassified), return a predicate over a collection of labels that holds when, for some key, the labels contain at least one `false` and no `true`, while caching every `(key, label)` answer including `null`.

### Steps

1. Allocate one empty `HashMap<Label, Boolean?>` per key position in `keys`.
2. When the returned predicate is called with a collection `held`, visit key indices `0 .. keys.lastIndex` in order.
3. For each index `at`, map every label in `held` to its cached classification: if the label is a key in `classified[at]`, reuse the stored value (including `null`); otherwise evaluate `classify(keys[at], label)`, store it in `classified[at]`, and use it.
4. If the mapped results contain `false` and do not contain `true`, return `true` immediately without inspecting later keys.
5. If no key holds, return `false`.

### Invariants

- For any `(at, label)` pair, `classify` is invoked at most once across all calls to the returned predicate, even when its result is `null`.
- Keys are tested in list order; a key after the first holding key is not tested for that record.
- Every label in `held` is classified for each key reached before deciding that key.
- A record with no `false` label (including an empty record or only `null` classifications) or with both `true` and `false` labels does not hold for that key.

### Termination

The key list and each input collection are finite; each call visits at most `keys.size` keys and `held.size` labels per key.

### Complexity

Expected O(1) hash lookup per `(key, label)` pair, at most one `classify` call per distinct pair reached, and O(K * R) time per predicate call for K keys tried and R labels in the record. Auxiliary space is O(P) for P distinct `(key, label)` pairs classified across calls, plus O(R) for the current key's classification list.
