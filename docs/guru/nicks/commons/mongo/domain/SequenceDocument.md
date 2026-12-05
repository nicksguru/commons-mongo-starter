# SequenceDocument

`guru.nicks.commons.mongo.domain.SequenceDocument` — module `commons-mongo-starter`.

The document backing named sequences in the `sequences` collection: its `_id` is the sequence name and `value` is the current counter. Persisted and incremented by `MongoSequenceServiceImpl` — app documents just consume the generated numbers via `MongoSequenceService`.

## Overview

- Extends `AuditableDocument<String>` — the ID (sequence name) is a string, and audit fields are maintained on each counter bump.
- `MONGO_COLLECTION = "sequences"` — the fixed collection name, declared on `@Document`.
- `@TypeAlias("sequence")` — the `_class` discriminator is stored short (no package prefix), keeping documents compact.
- `long value` — the current sequence value; the Lombok `@FieldNameConstants`-generated `SequenceDocument.Fields.value` is handy for manually constructed queries.
- Indexes (including the unique `_id` index crucial for the upsert-based increment) are created by DB migrations, not by code.

## Quick Start

```java
import guru.nicks.commons.mongo.service.MongoSequenceService;
import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Service
public class InvoiceNumberService {

    private final MongoSequenceService mongoSequenceService;

    public String nextInvoiceNumber() {
        long seq = mongoSequenceService.generateNextValue("invoice-number"); // 1, 2, 3, ...
        return "INV-%06d".formatted(seq);
    }

}
```

## Examples

### What the collection looks like

```javascript
// mongo shell, after several generateNextValue("invoice-number") calls:
{
  _id: "invoice-number",      // sequence name = document ID
  value: 42,                  // current counter
  createdDate: ISODate("..."),
  createdBy: {...},
  lastModifiedDate: ISODate("..."),
  lastModifiedBy: {...},
  _class: "sequence"          // @TypeAlias
}
```

### Manual counter reads

For manually constructed queries, use the generated field-name constants instead of string literals:

```java
import guru.nicks.commons.mongo.domain.SequenceDocument;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

SequenceDocument seq = mongoTemplate.findOne(
        new Query(Criteria.where(UNDERSCORE_ID).is("invoice-number")),
        SequenceDocument.class);
```

## Notes

- **Sequence names are document IDs:** generating values for a new name implicitly creates the sequence document (upsert); there is no pre-registration step.
- **The `_id` must be uniquely indexed** (the default for `_id`) — the atomic increment relies on `findAndModify` with `upsert`, and a non-unique index would allow duplicate sequence documents.
- **Cascade-save caveat applies:** per `@MongoCascadeSave` documentation, embedding a `SequenceDocument` in a cascade-saved field combined with `@Version` would break — this document deliberately has no version field either (inherited from `AuditableDocument`).

## See Also

- [MongoSequenceService](../service/MongoSequenceService.md) — the interface apps use to generate values
- [MongoSequenceServiceImpl](../impl/MongoSequenceServiceImpl.md) — the atomic `findAndModify` implementation
- [AuditableDocument](../audit/AuditableDocument.md) — the parent base class
- [Module README](../../../../../../README.md)
