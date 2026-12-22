# Label naming and claim

Declarations: [label naming and claim design](design-label-claim.md). The functions read and write the parents of an `IPoset` and require no Graph or Storage instance.

## Naming a derived label

### Problem

Frame the base and ordered parts separately and derive a deterministic Label for the supplied kind. Different partitions of the same text produce distinct framed inputs.

### Steps

1. Encode `base.core` and each part as generalized UTF-8.
2. Take the 16-byte [framed digest](spec-framed-digest.md#framed-digest-of-byte-parts) of the encoded base followed by the encoded parts.
3. Return the label whose text is the kind, an underscore and the digest.

### Invariants

- Equal inputs give equal labels.
- The digest input is injective on lists of parts, as in the framed digest.
- The function reads no poset; a label it names is recorded only by a claim.

### Termination

Each step consumes one part of a finite list.

### Complexity

O(S) time for S the total size of the base text and the parts; O(1) space besides the part being encoded.

## Claiming a child label

### Problem

Given a poset, a label, a parent key, a base and a supplier of parents, record the label under the base once and let every later claim of the label find the same parents; two claims of one label under different bases are an error.

### Steps

1. Read the recorded parents of the label.
2. If none are recorded, set the parents the supplier returns and return the label.
3. Otherwise, if the recorded parent under the key is the base, return the label.
4. Otherwise throw `IllegalStateException` naming the label, the key, the recorded parent and the base.

### Invariants

- The supplier must map `baseKey` to `base`. The first claim writes its map without verifying that entry. Serialize the read and possible write together.
- The supplier is called at most once, and only for a label with no recorded parents.
- A recorded label whose parent under the key is the base is returned with no write.

### Termination

The steps are a fixed sequence of at most one read of the parents and one write.

### Complexity

O(1) calls of `getParents` and `setParents` per claim; the cost of each is the poset's.

### Limits

The claim reads the parent map and compares only its entry at `baseKey`. Include other parents in the digest when they distinguish Labels.
