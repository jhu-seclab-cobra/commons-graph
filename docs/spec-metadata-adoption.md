# Checking one metadata entry

[Function contract](design-metadata-adoption.md) · [Storage](glossary/glossary-graph.md#storage) ·
[Storage invariants](model.md)

## Problem

Given a metadata key, an expected setting, conversions between settings and stored values,
a choice of whether to rewrite a match and a message function, ensure the key declares the
expected setting or reject the stored value without writing.

## Steps

1. Read the key once. If absent, continue at step 4.
2. Decode the stored value once. If decoding gives no setting or the setting differs from
   the expected one, report failure with the message for the decoded setting, using the
   original stored value when no setting was decoded. Stop.
3. If a match requires no rewrite, stop successfully.
4. Encode the expected setting and write it under the supplied key.

A stored value that cannot be decoded counts as present.

## Invariants

- A rejection precedes encoding and writing.
- A successful call leaves either the matching original value or the caller's encoding of the expected setting.

## Termination

The procedure has four steps with no repetition. Storage operations and callbacks must terminate.

## Complexity

One read, at most one decode, and at most one encode and write.
Time and auxiliary space are O(1) outside Storage operations, comparison and callbacks.
