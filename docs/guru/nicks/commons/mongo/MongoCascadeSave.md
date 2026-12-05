# MongoCascadeSave

`guru.nicks.commons.mongo.MongoCascadeSave` — module `commons-mongo-starter`.

Field annotation which marks `@DBRef`/`@DocumentReference` references for transparent cascade save: when the parent document is saved via Spring Data, the referenced object(s) are inserted/updated too (never removed). Put it on a field only together with a reference annotation — otherwise saving fails with `IllegalStateException`.

## Overview

- `@Target(ElementType.FIELD)`, runtime retention; works on single references and collections of references.
- Requires the field to also have `@DocumentReference` (recommended by Mongo) or `@DBRef` (a special document, not recommended by Mongo).
- Processed by `MongoCascadeSaveListener` on every Spring Data save; documents without an ID get their generated ID written back, so the parent's reference points to it.
- Children having an ID are saved in one ordered bulk `replaceOne(... upsert)` operation per document class — a single network round trip instead of one `save()` per document.
- Lifecycle events (including nested cascade saves) and before-convert callbacks (such as auditing) are preserved.

## Quick Start

```java
import guru.nicks.commons.mongo.MongoCascadeSave;
import guru.nicks.commons.mongo.audit.AuditableDocument;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.DocumentReference;

import java.util.List;

@Document
public class OrderDocument extends AuditableDocument<ObjectId> {

    @DocumentReference
    @MongoCascadeSave
    private CustomerDocument customer;

    @DocumentReference
    @MongoCascadeSave
    private List<OrderItemDocument> items;

}
```

```java
mongoTemplate.save(order); // customer and every item are saved too, before the order itself
```

## Examples

### Single reference and collection

Both single-object fields and `Iterable`-typed fields are cascaded. Documents already having an ID are persisted via one bulk operation per document class (a bulk operation targets a single collection); documents without an ID are saved one by one because only then Spring Data writes the generated ID back into the source object — and the parent's `@DBRef`/`@DocumentReference` needs that ID.

```java
@DocumentReference(lazy = false)
@MongoCascadeSave
private CustomerDocument customer;         // saved via bulk replace-upsert when it has an ID

@DBRef
@MongoCascadeSave
private List<OrderItemDocument> items;     // each item saved, new ones get their ID back
```

### Works with the FTS and audit machinery

Cascade saves go through `MongoTemplate.save(...)` / bulk operations which emit lifecycle events, so nested `FullTextSearchAwareDocument` children get their ngram fields rebuilt by `AbstractFullTextSearchAwareDocumentListener`, and `AuditableDocument` children get audited — all automatically.

## Notes

- **`@DocumentReference` must have `lazy = false`:** cascade save is incompatible with `lazy = true` — a `MappingException` is thrown at save time. (`@DBRef.lazy()` has no such restriction.) Lazy-loading proxies also misbehave on read: getters return non-null proxies even for null references, and a lazy single-object reference pointing to a missing document loads "successfully" but yields an empty object.
- **Incompatible with `@Version`:** the error is `Cannot save entity ID with version VER to collection COL. Has it been modified meanwhile?` — the implicit inserts done by cascade save count as modifications. This is why `AuditableDocument` ships without a `@Version` field.
- **No cascade removal:** children are only inserted/updated, never deleted.
- **Children must have an `@Id` field:** otherwise `MappingException` is thrown ("Cannot perform cascade save on object having no @Id field").
- **`@MongoCascadeSave` without a reference annotation** makes every save fail with `IllegalStateException("@CascadeSave without @DBRef/@DocumentReference")`.
- **Null references are skipped:** a `null` field value simply produces no cascade work.
- **Only Spring Data saves are intercepted:** the mechanism is based on Mongo Spring events; writes through the raw driver are invisible to it.

## See Also

- [MongoCascadeSaveListener](MongoCascadeSaveListener.md) — the listener triggering this annotation on every save
- [MongoCascadeSaveCallback](MongoCascadeSaveCallback.md) — the per-save callback doing the actual cascade work
- [AuditableDocument](audit/AuditableDocument.md) — document base which intentionally omits `@Version` for compatibility with this annotation
- [Module README](../../../../../README.md)
