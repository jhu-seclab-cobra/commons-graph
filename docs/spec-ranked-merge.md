# Property merge by rank

## Problem

Given a base and each writer's before-image and after-image, return the greatest present value among the base and the after-images under the supplied rank order. For this [Property merge](glossary/glossary-merge.md#property-merge), equal ranks of present values must identify equal values, so the [merge laws](model.md#merge-laws) hold in either writer order.

## Steps

1. Keep the base and decode its rank, using the supplied default for absence.
2. For each writer, decode the before-image to check it, then decode the after-image, including absence in both calls.
3. Skip an absent after-image. Keep a present after-image and its rank if the kept value is absent or the new rank is strictly greater.
4. After the last writer, return the kept value.

A rejected image stops the merge with the decoder's error. With no writers the base remains. If every candidate is absent the result is absent. The first present value wins over absence even when its rank is below the default.

## Invariants

- After each writer the kept value is the earliest maximum among the present candidates seen so far, with the base first.
- A before-image can fail validation but never competes with a candidate. A moved base needs no special case.
- Repeating a write leaves the maximum unchanged.

## Termination

Each step through the finite collection consumes one writer.

## Complexity

For W writers a successful merge makes 1 + 2W decoder calls and at most W comparisons. With bounded callbacks it takes O(1 + W) time and O(1) auxiliary space. It keeps no decoded cache.
