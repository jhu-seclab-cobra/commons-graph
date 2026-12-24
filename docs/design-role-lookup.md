# Role Lookup Design

## Design Overview

- **Classes:** `RoleLookup<P, R>` (final class) and its result `RoleMatch<P, R>` (data class), both in `edu.jhu.cobra.commons.graph.algorithm`, files `RoleLookup.kt` and `RoleMatch.kt`.
- **Relationships:** Calls only the four functions of the caller. It reads no graph or storage and keeps one `HashSet` of remembered positions.
- **Abstract:** None.
- **Exceptions:** None of its own; an exception of a caller function propagates.
- **Dependency roles:** The caller supplies the roles, the owner function, the position function and the existence test; the class holds no role name and no position type.

A construct (the owner) can have a position for each of several roles, for example the entry and the exit of a block, and each position can be looked up from its own side: which construct owns this position and in which role. The lookup answers that for a position, and it remembers a failed answer only where the failure cannot change. Steps and bounds: [Role lookup](spec-role-lookup.md).

## Class / Type Specifications

### `RoleLookup(roles: List<R>, owner: (P) -> P?, position: (R, P) -> P?, exists: (P) -> Boolean)`

Code: `algorithm/RoleLookup.kt`

- **Visibility:** Public final class; `P` has stable equality and hash code.
- **Responsibility:** Find the owner and role of a position and remember a null answer for a position that exists.
- **State:** One `HashSet<P>` of positions that exist and matched no role.
- **Lifetime:** As long as the caller needs the answers. Not thread-safe: the set has no lock, so one thread uses one lookup.

### `RoleMatch(owner: P, role: R)`

Code: `algorithm/RoleMatch.kt`

- **Visibility:** Public data class; the owner and the role of an answer.

## Function Specifications

### `lookup(position: P): RoleMatch<P, R>?`

- **Behavior:** Answers null at once for a remembered position. Otherwise calls `owner(position)`; when it gives an owner, calls `position(role, owner)` for each role in order until one equals the position, and answers the owner and that role. On a null answer, calls `exists(position)` and remembers the position when it holds. A non-null answer is never remembered.
- **Calls:** One `owner` call; at most one `position` call for each role; one `exists` call for a null answer; no call for a remembered position, which costs one set probe.
- **Errors:** None of its own.
- **Verification:** `RoleLookupTest` covers a role found, no owner, no role, a null remembered for an existing position, a null not remembered for an absent position, a position emitted later, and 5,000 positions looked up twice with no function called the second time.

## Caller Examples

```kotlin
val blocks = RoleLookup(
    roles = listOf("entry", "exit"),
    owner = flow::ownerOf,
    position = { role, owner -> flow.positionOf(role, owner) },
    exists = flow::holds,
)
val match = blocks.lookup(id)?.let { Site(it.owner, it.role) }
```
