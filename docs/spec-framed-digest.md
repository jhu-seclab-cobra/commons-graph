# Framed digest

Declarations: [framed digest design](design-framed-digest.md). The functions read byte parts and files; they require no Graph or Storage instance.

## Framed digest of byte parts

### Problem

Given a sequence of byte parts and a byte count n from 1 to 32, return the lowercase hexadecimal text of the first n bytes of the SHA-256 over the parts, such that two different lists of parts, including lists that join to the same bytes, give different digest input.

### Steps

1. Reject n outside 1..32.
2. Start one SHA-256.
3. For each part in order, feed the length of the part as 4 bytes, big endian, and then the bytes of the part.
4. Take the first n bytes of the result and write each as two lowercase hexadecimal digits.

### Invariants

- The digest input is injective on lists of parts: the lengths fix where each part ends, so ["ab"] and ["a", "b"] differ.
- The text has 2n characters, a prefix of the text for any larger n over the same parts.
- The sequence is consumed once; at most one part is held at a time.

### Termination

Each step consumes one part of a finite sequence.

### Complexity

O(S) time for S the total size of the parts plus 4 bytes per part; O(1) space besides the part being read.

## File parts of a path

### Problem

Given a directory or a regular file and a filter, return the parts of its files such that the same files at the same relative paths give the same parts in the same order.

### Steps

1. Require a directory or a regular file.
2. A regular file is the one file. A directory is the list of the files at any depth below it that the filter accepts.
3. Sort the files by their path relative to the receiver, compared as text.
4. For each file in that order yield the generalized UTF-8 of its relative path and then the bytes of the file, reading the file when the sequence reaches it.

### Invariants

- The order depends on relative paths only, never on the order the file system lists them.
- A regular file has the empty relative path.
- At most one file's bytes are held at a time.

### Termination

The listing is finite and each step consumes one file.

### Complexity

O(F log F) time for the sort of F file paths and O(B) for the B bytes read; O(F) space for the listing and the largest file.
