# Qualified Keys Design

## Design Overview

- **Classes:** Public `QualifiedTags` in `edu.jhu.cobra.commons.graph` (file `QualifiedTags.kt`).
- **Functions:** Public members `qualify`, `baseOf`, `qualifierOf` and `renamed`; `renamed` is `inline`.
- **Relationships:** Works on tag text only and depends on no Graph or Storage state. Sibling of [`PositionedTagCodec`](design-positioned-tag-codec.md): that codec writes and reads the endpoints of a key; `QualifiedTags` appends a fixed-width qualifier after such a key and splits it off again.
- **Abstract:** None; the separator, the qualifier width and the test that tells which tags carry a qualifier are constructor parameters, and the key type of `renamed` is a type parameter.
- **Exceptions:** `qualify` raises `IllegalArgumentException` for a qualifier of another width and the constructor for a negative width; `baseOf`, `qualifierOf` and `renamed` raise `IllegalStateException` for an accepted tag without the separator at its offset.
- **Dependency roles:** Stateless text helper. The caller owns the separator, the width, the accept test, the key type and every rule about which keys may be qualified; this class owns joining, splitting and the offset check.

Steps and bounds: [Qualified keys](spec-qualified-keys.md).

## Class / Type Specifications

### `QualifiedTags`

Code: `QualifiedTags.kt`

- **Visibility:** Public class.
- **Constructor:** `QualifiedTags(separator: Char, width: Int, accepts: (String) -> Boolean)`. `width` is not negative. `accepts` tells whether a complete tag carries a qualifier and is called once per `baseOf` and once per `qualifierOf`.
- **State:** The three constructor values only; immutable, and safe for concurrent use when `accepts` is.

## Function Specifications

### `QualifiedTags.qualify(base: String, qualifier: String): String`

- **Responsibility:** Return `base + separator + qualifier`.
- **Errors:** `IllegalArgumentException` when `qualifier.length != width`.

### `QualifiedTags.baseOf(tag: String): String`

- **Responsibility:** Return `tag` when `accepts(tag)` is false, and otherwise `tag` without its last `width + 1` characters.
- **Errors:** `IllegalStateException` when `accepts(tag)` and `tag[length - width - 1]` is not the separator or lies at offset 0 or before.

### `QualifiedTags.qualifierOf(tag: String): String?`

- **Responsibility:** Return the last `width` characters of an accepted `tag`, and `null` when `accepts(tag)` is false.
- **Errors:** As `baseOf`.

### `QualifiedTags.renamed(tag, keyOf, rename, qualify): K`

- **Visibility:** Public `inline`.
- **Responsibility:** Return `rename(keyOf(baseOf(tag)))` for a tag without a qualifier, and `qualify(thatKey, qualifierOf(tag))` for a tag with one. The caller's `qualify` may reject the renamed key or the qualifier, so a rule about the key stays with the caller.
- **Parameters:** `keyOf: (String) -> K` builds a key from base text; `rename: (K) -> K` sees the base key only; `qualify: (K, String) -> K` joins the renamed key and the qualifier.
- **Verification:** `QualifiedTagsTest` checks literal joined text, the split, a rejected tag, rename with a kept qualifier, the width error and the offset error.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.QualifiedTags

val tags = QualifiedTags(separator = '#', width = 4) { it.startsWith("G") }
val tag = tags.qualify("Gx@e:1:ab", "0123") // "Gx@e:1:ab#0123"
check(tags.baseOf(tag) == "Gx@e:1:ab" && tags.qualifierOf(tag) == "0123")
val renamed = tags.renamed(tag, keyOf = { it }, rename = { it.replace("ab", "cd") }, qualify = tags::qualify)
check(renamed == "Gx@e:1:cd#0123")
```
