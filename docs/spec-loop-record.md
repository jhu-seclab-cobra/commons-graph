# Loop record

Declarations and types: [loop record design](design-loop-record.md). The functions work on `NodeID`s, `Label`s and `ListVal`s; they require no Graph or Storage instance.

## Encode and decode

### Problem

Translate a loop record to a list of text values that a caller stores in a property, and translate such a list back to an equal record. A list of another shape is rejected.

### Steps

1. Encode. For each binding in record order write the list of four elements: the binding ID, the path ID, the list of the entry value IDs in their order with repeated values kept, and the list of the arrivals in their order. Write each arrival as the list of the source ID, the core of its label and the value ID. Return the list of the bindings.
2. Decode. For each element of the stored list require a list of four elements, and read the first two as text. Read the third element as a list and each of its elements as text. Read the fourth element as a list, and in each of its elements require a list of three elements: the source ID and the value ID are text, and the label core is text that makes the `Label` of the arrival. Return the record with the bindings in list order.
3. When a required list has another size, a required list is no list or a required text is no text value, stop with `IllegalStateException`; no partial record is returned.

### Invariants

- `decode(encode(r)) = r` for every record `r` of `NodeID`s: order, repeated entry values, labels and the count of bindings and arrivals are kept.
- `encode` never fails; the stored form has no element a record cannot produce.
- Each stored element is read at most once.

### Termination

Each step consumes one binding, entry value or arrival of a finite record or list.

### Complexity

O(B + E + W) time and space for B bindings, E entry values and W back-edge arrivals: one pass over the bindings, with one list or text value per element of the record, and no further copy.

## Mapping the nodes

### Problem

Given a record of nodes of one type and a function from that type to another, return the record of the mapped nodes with the same shape.

### Steps

1. For each binding in record order, apply the function to the binding, the path, each entry value in order, and, for each back edge in order, to its source and its value.
2. Keep each label as it is and return the bindings in the order they came.

### Invariants

- The result has the same number of bindings, entry values and back edges as the input, in the same order.
- The labels and the repeated entry values are kept; the function is applied once per occurrence, not once per distinct node.

### Termination

Each step consumes one element of a finite record.

### Complexity

O(B + E + W) calls of the function and O(B + E + W) space for the result, for B, E and W as above.
