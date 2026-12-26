# Persistent Backend Records

How the MapDB and Neo4j modules encode entities and properties. [`design-storage.md`](design-storage.md#backend-base-classes)
states the storage classes that use these records.

## MapDB records

`EntityPropertyMap` is the map from an entity's storage ID to its properties, held in two MapDB hash maps: one holds each
entity's set of property names, one each value under the key `<id>:<name>`.

- The property map of one entity is a live view that reads and writes these two maps.
- `update` applies a change in place, writes no untouched property and stores the name set once.
- Reading the value of an iterated entry whose property was removed fails with `NoSuchElementException`, so a lost value
  is never shown as `NullVal`.
- Keys use the internal `MapDbIDSerializer` (the ID as a serialized `IntVal`) and values use `MapDbValSerializer`, which bridges the
  byte-array `IValSerializer` of the value library to MapDB's `Serializer`.

Code: `storage/EntityPropertyMap.kt`, `storage/MapDbIDSerializer.kt`, `storage/MapDbValSerializer.kt`

## MapDB export files

`MapDbGraphIOImpl` writes a storage into one new MapDB file and reads it back.

- The lists `nodes` and `edges` hold one `MapVal` of properties per record and `meta` one `MapVal` of all metadata.
- A node record adds `_nid`, and an edge record adds `_esrc`, `_edst` and `_etag`. Export rejects a property under one of
  these names before it writes the file, because the structural value would overwrite it.
- Import assigns new IDs. Its filter tests the exported node IDs, and an edge with a filtered endpoint is skipped.
- A record without a structural key, or an edge whose endpoint ID the file has no node for, fails the import, so a file
  that export did not write is never read as a partial graph.

Code: `nio/MapDbGraphIOImpl.kt`

## Neo4j graph schema

Every entity carries its storage ID in `__sid__`, every edge its tag in `__tag__`; nodes have the one label `_N` and edges
the one relationship type `_E`. One index on `__sid__` for the node label and one for the relationship type serve the
lookups. Neo4j persists the ID as a `Long`. Storage metadata lives on one node with the label `_M` and the marker property
`__meta_id__`, so it persists across a reopen without appearing among the node IDs.

A user property is stored as the byte array of its serialized value. The names `__sid__`, `__tag__` and `__meta_id__` belong
to the schema: reading or writing a property under one of them raises `InvalidPropNameException`, and the key set of an
entity leaves them out.

Code: `storage/Neo4jSchema.kt`, `storage/Neo4jEntityProperties.kt`
