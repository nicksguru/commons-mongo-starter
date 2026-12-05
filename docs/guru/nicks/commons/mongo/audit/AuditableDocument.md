# AuditableDocument

`guru.nicks.commons.mongo.audit.AuditableDocument` — module `commons-mongo-starter`.

Abstract MongoDB document base which keeps track of who and when created/modified it. Extend it in your app `@Document` classes to get the `@Id` primary key, `Persistable` semantics and the four audit fields filled automatically by Spring Data auditing (wired by `CommonsMongoAutoConfiguration`).

## Overview

- Fields: `@Id T id`, `@CreatedDate Instant createdDate`, `@CreatedBy AuditDetailsDocument createdBy`, `@LastModifiedDate Instant lastModifiedDate`, `@LastModifiedBy AuditDetailsDocument lastModifiedBy`.
- `isNew()` returns `id == null` — Spring Data treats ID-less documents as new and inserts them.
- Generic parameter `T` is the `_id` type: usually `ObjectId`, or `UUID` (generate with `UuidUtils.generateUuidV4()`) when the creation timestamp should not be revealed by the ID itself.
- Lombok-equipped: `@Data`, `@NoArgsConstructor`, `@FieldNameConstants` (per-field name constants), `@SuperBuilder(toBuilder = true)` — subclasses should mirror these annotations.
- No `@Version` field: optimistic locking is intentionally omitted because it's incompatible with `@MongoCascadeSave` cascade saves.

## Quick Start

```java
import guru.nicks.commons.mongo.audit.AuditableDocument;
import guru.nicks.commons.mongo.audit.AuditDetailsDocument;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@NoArgsConstructor
@SuperBuilder(toBuilder = true)
@EqualsAndHashCode(callSuper = true)
@Document
public class UserDocument extends AuditableDocument<ObjectId> {

    private String username;

}
```

Saving through any Spring Data repository populates the audit fields automatically:

```java
userDocumentRepository.save(new UserDocument());
// createdDate/createdBy/lastModifiedDate/lastModifiedBy are now set
```

## Examples

### Choosing the ID type

`ObjectId` embeds the creation time; use `UUID` when that must not leak, generating it fast with `UuidUtils.generateUuidV4()`. All documents stored in the same collection must use the same ID representation — mixing app-generated true strings and Mongo-generated `ObjectId`s breaks such operators as `$lookup` (the difference stays hidden under the hood).

```java
@Data
@NoArgsConstructor
@SuperBuilder(toBuilder = true)
@EqualsAndHashCode(callSuper = true)
@Document
public class SecretDocument extends AuditableDocument<UUID> {

    private String payload;

}

SecretDocument doc = SecretDocument.builder()
        .id(UuidUtils.generateUuidV4())
        .payload("...")
        .build();
```

### Manual IDs and audit data

Spring auditing does not set `createdDate`/`createdBy` when the primary key is assigned manually. For such documents — and for low-level writes bypassing listeners (`BulkOperations` etc.) — assign audit data explicitly:

```java
SecretDocument doc = SecretDocument.builder()
        .id(UUID.randomUUID())
        .build();

EnhancedMongoRepository.assignAuditData(doc); // fills createdDate + created/modified by/date
```

### Audit fields in DTO mapping

When mapping documents to DTOs with MapStruct, exclude the audit fields with `@IgnoreMongoAuditFields` — they are filled by auditing, never copied from DTOs. To expose them to clients, `MongoAuditDetailsMapper` maps a document's audit details to `AuditDetailsDto`.

## Notes

- **Who is "who":** `createdBy`/`lastModifiedBy` are `AuditDetailsDocument` values (user ID + trace ID) produced by `MongoAuditor` from the current Spring Security principal; when there is no authenticated `UserDetails`, they stay `null`.
- **Manually setting the primary key prevents Spring Data from setting `createdDate`/`createdBy`** — use `EnhancedMongoRepository.assignAuditData(...)` in that case.
- **No `@Version`:** adding one breaks cascade saves with `Cannot save entity ID with version VER to collection COL. Has it been modified meanwhile?` — implicit inserts by `@MongoCascadeSave` count as modifications.
- **MongoDB has no time zones:** dates are stored as native `Date`; `CommonsMongoAutoConfiguration` registers `Instant`-friendly converters (`ZonedDateTime`/`LocalDate` ↔ `Date`, always UTC) — read back values through those types.
- **`createdDate` shouldn't be validated `@NotNull`:** it's assigned automatically upon entity (audit) processing, not by app code.

## See Also

- [AuditDetailsDocument](AuditDetailsDocument.md) — the embedded auditor snapshot stored in `createdBy`/`lastModifiedBy`
- [MongoAuditor](MongoAuditor.md) — resolves the current auditor from Spring Security
- [CommonsMongoAutoConfiguration](../config/CommonsMongoAutoConfiguration.md) — enables Mongo auditing and registers date/decimal converters
- [FullTextSearchAwareDocument](../domain/FullTextSearchAwareDocument.md) — audit-aware base adding full-text search fields
- [MongoCascadeSave](../MongoCascadeSave.md) — the reason this base class ships without `@Version`
- [IgnoreMongoAuditFields](../mapper/IgnoreMongoAuditFields.md) — MapStruct meta-annotation for the four audit fields
- [Module README](../../../../../../README.md)
