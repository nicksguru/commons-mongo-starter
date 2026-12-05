# MongoCascadeSaveCallback

`guru.nicks.commons.mongo.MongoCascadeSaveCallback` — module `commons-mongo-starter`.

Spring `ReflectionUtils.FieldCallback` which persists the `@DBRef`/`@DocumentReference` fields annotated with `@MongoCascadeSave` of one parent document. Created per save event by `MongoCascadeSaveListener` — you never instantiate or register it yourself; this page documents what exactly happens on save.

## Overview

- Called before all writes (for every field of every saved document), not only for annotated fields: unannotated fields return immediately; `@MongoCascadeSave` without `@DBRef`/`@DocumentReference` fails with `IllegalStateException`.
- `@DocumentReference` with `lazy = true` aborts the save with `MappingException`; `null` field values are skipped.
- Saves cascade children per document class: with an ID — one ordered `BulkOperations` with `replaceOne(..., new FindAndReplaceOptions().upsert())` (save semantics: replace whole document or insert); without an ID — individual `MongoTemplate.save(...)` so the generated ID is written back into the source object.
- Lifecycle events (nested cascade saves) and before-convert callbacks (such as auditing) are preserved because bulk operations emit them too.
- Verifies that each child class has an `@Id` field, cached in a static Caffeine cache (`CLASS_HAS_PRIMARY_FIELD_CACHE`) so the reflection cost is paid once per class.

## Quick Start

```java
// Wired for you by MongoCascadeSaveListener on every save:
@DocumentReference(lazy = false)
@MongoCascadeSave
private CustomerDocument customer; // saved right before the parent document
```

## Examples

### Save strategy per child state

Documents having an ID are collected per class and persisted with a single bulk operation (one bulk operation targets a single collection, hence the grouping). The ID used for matching is taken from the converted BSON document (its real stored representation, e.g. `String` vs `ObjectId`), not from the Java field.

```java
// conceptually, for one field's children:
Document converted = new Document();
mongoTemplate.getConverter().write(child, converted);
Object id = converted.get(UNDERSCORE_ID);

if (id == null) {
    mongoTemplate.save(child);           // ID written back into 'child'
} else {
    bulkOps.replaceOne(new Query(Criteria.where(UNDERSCORE_ID).is(id)), child,
            new FindAndReplaceOptions().upsert());
}
```

### Error conditions

```java
@MongoCascadeSave
private CustomerDocument noRefAnnotation;
// IllegalStateException("@CascadeSave without @DBRef/@DocumentReference") on every save

@DocumentReference(lazy = true)
@MongoCascadeSave
private CustomerDocument lazyCustomer;
// MappingException("@DocumentReference must have lazy=false for ...") on every save

@DBRef
@MongoCascadeSave
private NoIdFieldDocument broken;        // MappingException: no @Id field in the child class
```

## Notes

- **A new instance per save event:** the callback is constructed by `MongoCascadeSaveListener` for each `BeforeConvertEvent`; the `@Id`-field knowledge cache is `static` for this reason.
- **Inaccessible fields are tolerated:** if `ReflectionUtils.makeAccessible(field)` throws `InaccessibleObjectException`, the field is skipped with a warning — cascade save is simply not applicable to it.
- **`@DBRef`/`@DocumentReference` without `@MongoCascadeSave`** is fine — referenced objects already existing in the DB are just referenced, not cascaded (a trace-level hint is logged).
- **Ordered bulk mode:** children of one class go into a single `BulkOperations.BulkMode.ORDERED` batch executed once.

## See Also

- [MongoCascadeSave](MongoCascadeSave.md) — the annotation selecting fields for this callback, with lazy-loading gotchas
- [MongoCascadeSaveListener](MongoCascadeSaveListener.md) — creates this callback per save event
- [Module README](../../../../../README.md)
