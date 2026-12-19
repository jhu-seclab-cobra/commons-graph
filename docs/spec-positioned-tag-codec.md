# Positioned Tag Codec

Declaration: [Positioned tag codec design](design-positioned-tag-codec.md). The codec encodes and decodes zero, one or two [`NodeID`](design-entity.md#nodeid) endpoints as text without touching any Graph or Storage instance.

## Length-Prefixed Framing

### Problem

Write a string `s` as `<decimal length>:<s>` and read one framed component starting at `offset` in `text` with length at least `minimumLength`, keeping any colon inside the component opaque.

### Steps

1. `writeLengthPrefixed(s)` returns `"${s.length}:$s"`.
2. `readLengthPrefixed(text, offset, minimumLength)`:
   1. If `offset < 0` or `offset >= text.length`, return `null`.
   2. Let `colon` be the first `:` at or after `offset`. If `colon <= offset`, return `null`.
   3. Parse ASCII decimal digits in `text[offset ..< colon]` into a non-negative `Int` `k`, returning `null` on any non-digit character or `Int` overflow.
   4. Let `start = colon + 1`. If `k < minimumLength` or `k > text.length - start`, return `null`.
   5. Return `Pair(text.substring(start, start + k), start + k)`.

### Invariants

- The span `k` is checked against `text.length - start` before slicing, avoiding overflow and out-of-bounds reads.
- Every character inside the `k`-character span is opaque, including `:`.
- `readLengthPrefixed(writeLengthPrefixed(s) + tail, 0, 0)` returns `Pair(s, writeLengthPrefixed(s).length)` for every `s` and `tail`.

### Complexity

`O(|s|)` time and space for writing; `O(digits + k)` time for reading, with zero allocation for digit parsing and one substring plus one `Pair` for the result.

## Positioned Endpoint Codec

### Problem

Given nonempty prefix-free strings `singlePrefix` and `pairPrefix`, encode empty, single and pair endpoints into text and decode text back into the list of `NodeID`s, rejecting malformed inputs with `IllegalStateException`.

### Steps

1. `empty` is `""`; `encodeSingle(n)` returns `"$singlePrefix$n"`; `encodePair(a, b)` returns `"$pairPrefix${a.length}:$a$b"`.
2. `decode(text, errorPrefix)`:
   1. If `text.isEmpty()`, return `emptyList()`.
   2. If `text.startsWith(singlePrefix)`: require `text.length > singlePrefix.length` or throw `IllegalStateException("$errorPrefix: $text")`; return `listOf(text.substring(singlePrefix.length))`.
   3. If `text.startsWith(pairPrefix)`:
      1. Set `offset = pairPrefix.length` and locate the first `:` at or after `offset`.
      2. Parse the non-negative decimal `Int` `k` in `text[offset ..< colon]`.
      3. Set `start = colon + 1`. Require `colon > offset`, `k != null`, `k >= 1`, and `k < text.length - start` (ensuring a nonempty remainder); otherwise throw `IllegalStateException("$errorPrefix: $text")`.
      4. Set `split = start + k` and return `listOf(text.substring(start, split), text.substring(split))`.
   4. Otherwise throw `IllegalStateException("$errorPrefix: $text")`.

### Invariants

- Empty, single and pair forms are disjoint because `singlePrefix` and `pairPrefix` are nonempty and prefix-free.
- `decode(empty) == []`; `decode(encodeSingle(n)) == [n]` for nonempty `n`; `decode(encodePair(a, b)) == [a, b]` for nonempty `a` and `b`, including IDs containing `:`.

### Termination

One bounded loop over the decimal digits of the length prefix; all other operations are constant-step string checks and slices.

### Complexity

- Empty decode: `O(1)` time, zero allocations.
- Single decode: `O(|text|)` time, one substring and one singleton list.
- Pair decode: `O(|text|)` time, two substrings (`first` and `second`) and one two-element list, with zero allocation for parsing the decimal length and no intermediate `Pair`.
