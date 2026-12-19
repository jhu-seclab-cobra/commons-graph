# Ranked selection

Declarations: [ranked selection design](design-ranked-selection.md). The functions work on records that hold labels in layers and require no Graph or Storage instance.

A record holds a set of labels in each of three layers: visible, active and frozen. The caller gives the rank of a label, where a lower rank is nearer, and gives null for a label that does not rank. The context of a label is a label too; a label of the active layer hides the frozen labels of its context.

## Selecting the nearest records

### Problem

Among the records of one read, find the records whose labels rank least. Start rule: every record is a candidate.

### Steps

1. For each record, take the least rank over its visible labels.
2. When that rank is zero, or the read has one record, it is the rank of the record. Otherwise take the least rank over the frozen labels too, and use the smaller of the two ranks when both exist, or the one that exists.
3. Leave out a record with no ranked label.
4. Keep the records of the least rank, in input order.

### Invariants

- The frozen layer of a record is read only when its visible rank is not zero and the read has more than one record.
- Records of equal rank stay together, in input order.

### Termination

One pass over the records and one over their labels.

### Complexity

Time O(R + L) for R records and L labels read; space O(R) for the ranked list.

## Selecting one record by layer

### Problem

Find the single record whose active labels, or else whose visible frozen labels, rank least. Start rule: a record that owns the read label has rank zero.

### Steps

1. Scan the records in order. A record that owns the read label has rank zero; any other has the least rank of its active labels, and none when it ranks no label. Keep the first record of the least rank.
2. When the scan reached rank zero, stop and return the record.
3. Collect the context of every active label of every scanned record.
4. For each record, rank its frozen labels whose context is not collected. A record of a rank below the best so far replaces the selection.
5. Return the selection, or null when no record ranks.

### Invariants

- Rank zero ends the scan before the contexts or the frozen layer are read.
- An earlier record wins a tie in both scans.
- A context written in the active layer hides every frozen label of that context.

### Termination

Two passes over the records.

### Complexity

Time O(R + L); space O(R) for the scanned active sets and O(C) for the collected contexts.

## Rows of one group

### Problem

For the records of one group, report each record's best labels with the layer that holds them. Start rule: a lone record whose visible rank is zero, or exists when the group is alone, is a row without a frozen read.

### Steps

1. For a lone record, take its least visible rank; when it is zero, or exists and the group is the only group of the read, report its visible labels of that rank and stop.
2. Otherwise, a record holds its active labels and its frozen labels whose context no active label of the group has. A record whose visible labels equal its frozen labels reads its active layer as the visible labels.
3. Rank each record by the least rank over the labels it holds; leave out a record that holds no ranked label.
4. Report the visible labels of that rank as the row of the visible layer; when there is none, report the held labels of that rank as the row of the frozen layer.

### Invariants

- The rows keep the order of the records.
- A frozen label of a written context is held by no row.

### Termination

One pass over the records and their labels.

### Complexity

Time O(R + L); space O(L).

## Enumeration

### Problem

List the records, or the rows, that a read without a label covers. Start rule: the supremum is tried first.

### Steps

1. Find the first of `Label.SUPREMUM` and `Label.INFIMUM` that any record holds in the visible or the frozen layer.
2. Keep the records that hold it; without a bound keep every record.
3. For rows, a record gives a row of its visible labels and then a row of its frozen labels, each when it has any left after the bound.

### Invariants

- The supremum wins over the infimum when both exist.

### Termination

One pass over the records for the bound and one for the rows.

### Complexity

Time O(R + L); space O(R).
