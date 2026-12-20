# Glossary — Merge operations

## Merge operations

### Property merge
- **Definition:** The operation that computes one property value from its base value and each writer’s before-image and after-image, or rejects changes that conflict under the selected law.
- **Example:** Base 1 and two changes from 1 to 2 under `EQUAL_OR_FAIL` → the merged value 2.
- **Source:** `PropertyMerge.kt` `PropertyMergeLaw`; `RankedMerge.kt` `rankedMergeLaw`; `docs/model.md` Merge Laws

### Member merge
- **Definition:** The Property merge of a value that encodes a set of members: the base members plus every writer’s additions minus every writer’s removals, with key presence chosen by four options.
- **Example:** Base {a,b}, changes {a,b} to {a,b,c} and {a,b} to {a} with removals applied → {a,c}.
- **Source:** `MemberMerge.kt` `mergeMembers`, `memberMergeLaw`; `MemberMergeOptions.kt` `MemberMergeOptions`

### Equal-result merge
- **Definition:** The Property merge in which every writer must reach an equal result under a supplied equality, and the least after-value under a supplied order is kept.
- **Example:** Base 1 and two changes from 1 to values equal under the equality → the lesser of the two after-values; unequal results → `MergeConflictException`.
- **Source:** `EqualResultMerge.kt` `mergeEqualResults`

### Owner union
- **Definition:** The operation that adds to a base owner set every owner added by a writer relative to that writer’s before-image.
- **Example:** Base {a}, changes {a} to {a,b} and {a} to {a,c} → {a,b,c}.
- **Source:** `NodeOwners.kt` `LAW`; `docs/model.md` Merge Laws
