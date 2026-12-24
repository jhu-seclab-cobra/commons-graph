# Checking one metadata entry

## Design Overview

The public `adoptMeta` extension in `edu.jhu.cobra.commons.graph.storage` of `commons-graph`
uses [IStorage](design-storage.md#istorage) for metadata access. The caller defines the
representation, match policy for writes and error message. See the [steps](spec-metadata-adoption.md).

## Function Specifications

```kotlin
public fun <T : Any> IStorage.adoptMeta(
    key: String,
    expected: T,
    encode: (T) -> IValue,
    decode: (IValue) -> T?,
    writeOnMatch: Boolean,
    refusal: (found: Any) -> String,
): Unit
```

- **Input** is a metadata key and a non-null setting. Decoding an encoding must recover
  the setting. A null decode signals an incompatible representation. The caller excludes
  concurrent changes to the entry and supplies callbacks that leave it unchanged.
- **Behavior** adopts the setting for a missing entry. A matching entry is rewritten
  only if `writeOnMatch` is true.
- **Output** is `Unit`. Only a write invokes `encode`.

Code: `storage/MetadataAdoption.kt`

## Exception / Error Types

An incompatible entry raises `IllegalStateException` without a write. The message function
receives the decoded setting or the stored `IValue` if decoding returned null.
Storage and callback failures propagate.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.storage.NativeStorageImpl
import edu.jhu.cobra.commons.graph.storage.adoptMeta
import edu.jhu.cobra.commons.value.StrVal

val storage = NativeStorageImpl()
storage.adoptMeta("mode", "compact", ::StrVal, { (it as? StrVal)?.core }, writeOnMatch = false) {
    "Unexpected mode $it"
}
check(storage.getMeta("mode") == StrVal("compact"))
```
