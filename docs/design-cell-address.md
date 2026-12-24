# Cell Address Design

## Design Overview

- **Classes:** Public `CellCoordinates`.
- **Relationships:** Depends on no other type of the library. Its names serve the `cellName` and `cellAddress` of an
  `IndexedPropertyCodec`, which builds and reads the property names of the cells of one family.
- **Abstract:** None; the prefix is a constructor parameter.
- **Exceptions:** `IllegalArgumentException` from `decode`; `IllegalStateException` from `decodeWithIdentifier`.
- **Dependency roles:** `CellCoordinates` owns the length-prefixed framing and the canonical-name check. The caller
  owns the prefix, the meaning and the number of the components, the check that a name starts with the prefix, and the
  words of its failure message for a name with the wrong framing.

The class lives in `edu.jhu.cobra.commons.graph.storage`. A cell name is a prefix followed by components; a component
is its decimal length, a colon and that many characters, so a component may contain a colon. Steps and bounds:
[Cell address](spec-cell-address.md).

## Class / Type Specifications

### `CellCoordinates`

- **Responsibility:** Build the canonical name of the components of one cell and read the components back.
- **Constructor:** `CellCoordinates(prefix)`. `prefix` is the leading text of every name of the family.
- **State:** `prefix` only; no mutable state.
- **Threading:** Safe for concurrent use.

Code: `storage/CellCoordinates.kt`

## Function Specifications

### `encode(vararg components: String): String`

- **Responsibility:** The canonical name: the prefix, then each component as its length, a colon and its text.
- **Behavior:** One pass over the components.

### `decode(name: String, count: Int, framing: String): List<String>`

- **Responsibility:** The `count` components of `name` that follow its prefix, which the caller has checked.
- **Errors:** `IllegalArgumentException("Invalid cell coordinate length")` when a component has no colon after its
  offset, a length that is not a decimal integer, a negative length or a length beyond the end of the name.
  `IllegalArgumentException(framing)` when text remains after the last component or the canonical name of the
  components differs from `name`, as for a length with a sign or a leading zero.
- **Behavior:** Each component is read once and the canonical name is built once.

### `decodeWithIdentifier(name: String, malformed: String): Pair<String, String>`

- **Responsibility:** The first component of `name` and the text after it, the identifier.
- **Errors:** `IllegalStateException(malformed)` when the component is unreadable or the identifier is empty.
- **Behavior:** One component read; the name is not compared with its canonical name, because the identifier is the
  rest of the name.

## Exception / Error Types

- `IllegalArgumentException` reports a name that no cell has, so a codec that returns an address reports it as an
  invalid argument.
- `IllegalStateException` reports a name that a stored cell family can no longer be read from.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.CellCoordinates

val cells = CellCoordinates("cell:")
val name = cells.encode("left", "a:b")             // "cell:4:left3:a:b"
val (left, right) = cells.decode(name, 2, "Invalid cell framing")
check(left == "left" && right == "a:b")

val (owner, id) = cells.decodeWithIdentifier("cell:4:leftn1", "Invalid result cell")
check(owner == "left" && id == "n1")
```
