# Qualified Keys

Declaration: [Qualified keys design](design-qualified-keys.md). The operations read and write tag text only, without touching any Graph or Storage instance.

## Join, Split and Rename

### Problem

Given a separator `s`, a width `w` and a test `accepts` over complete tags, append a qualifier of `w` characters after `s` to a base key text, recover the base text and the qualifier from a tag that `accepts`, and replace the base key of a tag while keeping its qualifier.

### Steps

1. `qualify(base, q)`: require `q.length == w`, then return `base + s + q`.
2. `separatorOffset(tag)`, used by the two reads below: let `o = tag.length - w - 1`; require `o > 0` and `tag[o] == s`, otherwise throw `IllegalStateException`; return `o`.
3. `baseOf(tag)`: if `accepts(tag)` is false, return `tag`; otherwise return `tag.substring(0, separatorOffset(tag))`.
4. `qualifierOf(tag)`: if `accepts(tag)` is false, return `null`; otherwise return `tag.substring(separatorOffset(tag) + 1)`.
5. `renamed(tag, keyOf, rename, qualify)`: let `r = rename(keyOf(baseOf(tag)))`; let `q = qualifierOf(tag)`; return `r` when `q` is `null`, and `qualify(r, q)` otherwise.

### Invariants

- `baseOf(qualify(b, q))` is `b` and `qualifierOf(qualify(b, q))` is `q` for a nonempty `b` and a `q` of width `w`, when `accepts` accepts the joined tag.
- A tag that `accepts` rejects is returned by `baseOf` unchanged and has no qualifier, whatever characters it holds at the offset.
- The separator may also occur inside the base and inside the qualifier; only the character at offset `length - w - 1` is read.
- The base is nonempty for an accepted tag, so a tag that is only a qualifier is rejected.

### Termination

No loop. Each step is a constant number of string slices and calls of the supplied lambdas.

### Complexity

- `qualify`: `O(|base| + w)` time, one string of that length.
- `baseOf`, `qualifierOf`: one call of `accepts`, then `O(|tag|)` time for one substring; none for a rejected tag.
- `renamed` calls `baseOf`, `qualifierOf`, `keyOf` and `rename` once each, so `accepts` runs twice. It calls `qualify` only when `qualifierOf` returns a qualifier. It allocates no list, map or `Pair`.
