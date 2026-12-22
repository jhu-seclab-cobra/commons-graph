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

Sorting F file paths takes O(F log F) comparisons. Reading B file bytes takes O(B) time. Allow space for the path list, path text and the largest file read. Count relative-path comparisons and encoding separately from file bytes.

## Framed digest of text parts

### Problem

Given a sequence of text parts (or an iterable of text parts to sort first) and a byte count n from 1 to 32, return the framed SHA-256 hex text so that order-sensitive sequences keep their order and unordered collections depend only on their multiset of strings.

### Steps

1. For `framedTextDigestHex(parts: Sequence<String>, byteCount: Int)`, encode each text part with `encodeGeneralizedUtf8` as the sequence is consumed and feed it to `framedDigestHex(Sequence<ByteArray>, Int)`.
2. For `framedSortedDigestHex(parts: Iterable<String>, byteCount: Int)`, sort `parts` in natural text order into one list and pass `sorted.asSequence()` to `framedTextDigestHex(Sequence<String>, Int)`.

### Invariants

- Generalized UTF-8 is injective on Kotlin strings, including unpaired surrogates, so two distinct string lists produce distinct byte parts.
- `framedSortedDigestHex` produces the same digest for any permutation of the same list of strings.

### Complexity

`framedTextDigestHex` runs in O(S) time and O(1) extra space besides the part being encoded; `framedSortedDigestHex` adds O(K log K) time and O(K) space for sorting K strings.

## Keyed decimal-framed bytes

### Problem

Given `(key, bytes)` pairs, produce one byte array where duplicate keys resolve deterministically, entries appear in key order, and each payload is prefixed by its ASCII decimal byte length and a colon.

### Steps

1. Keep the first entry for each distinct key (`distinctBy { it.first }`) and sort the kept entries by key in natural text order (`sortedBy { it.first }`).
2. Return an empty byte array if no entry is present.
3. For each kept `(key, bytes)` in order, write the ASCII decimal representation of `bytes.size`, the byte `:` (`0x3A`), and `bytes` into one buffer.

### Invariants

- Keeping the first entry per key and sorting by key makes the output independent of duplicate order after the first occurrence and independent of input order for distinct keys.
- Each length prefix delimits its payload byte sequence unambiguously within the concatenated buffer.

### Complexity

For K inputs, U distinct keys and B kept payload bytes, allow O(U + B) space including framing even for empty payloads. Charge key comparisons separately. Deduplication requires K expected constant-time hash operations. Sorting takes O(U log U) comparisons and writing takes O(U + B) time.

## Code-unit bytes

### Problem

Given a text, produce its raw UTF-16 code units in big-endian byte order without replacing unpaired surrogates.

### Steps

1. Reject `length > Int.MAX_VALUE / Char.SIZE_BYTES` before allocating.
2. Allocate one byte array of `2 * length` bytes and write each 16-bit code unit, high byte first.

### Invariants

- Distinct Kotlin strings of length within the bound map injectively to distinct byte arrays, preserving every unpaired surrogate unit.

### Complexity

O(L) time and space for a text of L UTF-16 code units, with one allocation.
