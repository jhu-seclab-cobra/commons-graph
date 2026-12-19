# Thread-Scoped Value Design

## Design Overview

- **Classes:** `ThreadScopedValue<T : Any>` (final class) in `edu.jhu.cobra.commons.graph`.
- **Relationships:** A caller holds one object per scope it needs and reads `current` where it needs the value. No other library class uses it.
- **Abstract:** None.
- **Exceptions:** None of its own; an exception of the action propagates after the enclosing value is restored.
- **Dependency roles:** Stateful holder over a `ThreadLocal`.

A `ThreadScopedValue` gives code that runs inside a synchronous action a value that outer code chose, without passing it down each call. The class holds no domain name: the caller states the type of the value and the value that holds outside any action. An action that starts another thread does not pass the value to it. No algorithm needs a specification page: the three operations are a read, a set and a restore of one thread-local slot.

## Class / Type Specifications

### `ThreadScopedValue<T : Any>(outside: T)`

- **Visibility:** Public final class.
- **Responsibility:** Hold the value of the innermost running action of the calling thread, or `outside` when none runs.
- **State:** One `ThreadLocal` that holds the value of the innermost action of each thread, absent outside any action.
- **Lifetime:** As long as the owner of the scope; a thread holds no value after its outermost action returns.

## Function Specifications

### `current: T`

- **Visibility:** Public property.
- **Behavior:** The value of the innermost action of the calling thread that `within` started with a non-null value, or `outside` when no such action runs.

### `within(value: T?, action: () -> R): R`

- **Visibility:** Public.
- **Responsibility:** Run `action` with `value` as `current`.
- **Behavior:** A null `value` runs `action` directly and touches nothing, so `current` stays that of the enclosing action. Otherwise it remembers the enclosing value, sets `value`, runs `action` and, in `finally`, sets the enclosing value back, or removes the slot when there was none, also when `action` throws. Returns the result of `action`.
- **Errors:** The exception of `action` propagates unchanged.
- **Verification:** `ThreadScopedValueTest` covers the outside value, a nested restore, a null value inheriting the enclosing value, and a throwing action, and that another thread sees the outside value.

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.graph.ThreadScopedValue

class Session {
    private val owner = ThreadScopedValue("anonymous")

    val user: String get() = owner.current

    fun <R> asUser(name: String?, action: () -> R): R = owner.within(name, action)
}
```
