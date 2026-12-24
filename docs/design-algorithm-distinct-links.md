# Linking distinct sources

## Design Overview

The public inline function `linkDistinct` in `commons-graph`, package
`edu.jhu.cobra.commons.graph.algorithm`, selects sources by key.
The caller supplies the action that links one source to its target.
[Steps and bounds](spec-algorithm-distinct-links.md) define the order.

## Function Specifications

Code: `algorithm/DistinctLinks.kt`

```kotlin
public inline fun <T, K> linkDistinct(
    sources: Iterable<T>,
    idOf: (T) -> K,
    skip: K,
    seen: MutableSet<K> = HashSet(),
    link: (T) -> Unit,
): Unit
```

- **Input** is a finite iterable with stable keys. The callbacks leave the iterable
  and set unchanged. The caller gives the function exclusive use of the set.
- **Behavior** selects the first source for each new key other than `skip`.
  The action runs before the next source is requested. A caller that must finish reading
  before it writes can collect the selected sources and write from that list.
- **Output** is `Unit`. The function adds the selected keys to `seen`. Sharing the set
  assigns a key to the first target that accepts it. The default set lasts one call.

## Exception / Error Types

Iteration and callback failures propagate. A key added before a failing action stays in the set.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.algorithm.linkDistinct

val seen = hashSetOf<String>()
val links = mutableListOf<Pair<String, String>>()
for (target in listOf("a", "b")) {
    linkDistinct(listOf("a", "c", "c"), { it }, skip = target, seen = seen) { links += it to target }
}
check(links == listOf("c" to "a", "a" to "b"))
```
