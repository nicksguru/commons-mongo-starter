# AuditDetailsDocument

`guru.nicks.commons.mongo.audit.AuditDetailsDocument` — module `commons-mongo-starter`.

Embedded audit snapshot stored in the `createdBy`/`lastModifiedBy` fields of `AuditableDocument`: the acting user's ID plus the trace ID of the request that made the change. Created by `MongoAuditor` from the current Spring Security principal.

## Overview

- Two fields: `userId` (may not correspond to an existing user — the user may have been deleted) and `traceId` (taken from `LogContext.TRACE_ID`).
- `AuditDetailsDocument(UserDetails)` constructor: assigns `traceId` from the log context and `userId` via reflection from the `'id'` property of the `UserDetails` instance — `UserDetails` itself has no `id` property, but app subclasses may; property errors are logged and ignored (userId stays null).
- Lombok-equipped: `@Data`, `@NoArgsConstructor`, `@AllArgsConstructor`, `@Builder`, `@FieldNameConstants`; implements `Serializable`.

## Quick Start

```java
import guru.nicks.commons.mongo.audit.AuditDetailsDocument;
import org.springframework.security.core.userdetails.UserDetails;

// In app code you normally never build it yourself — MongoAuditor does:
UserDetails principal = ...; // your UserDetails subclass with an 'id' property
AuditDetailsDocument auditor = new AuditDetailsDocument(principal);
// auditor.getUserId()    -> principal's 'id' property (stringified)
// auditor.getTraceId()   -> current LogContext.TRACE_ID, or null
```

## Examples

### What ends up in the document

When a `UserDocument` is saved through Spring Data auditing, the resolver chain is: `MongoAuditor.getCurrentAuditor()` → principal cast to `UserDetails` → this constructor. Trace IDs let you correlate the DB audit entry with the log lines of the very request that modified the document.

```java
AuditDetailsDocument created = doc.getCreatedBy();
created.getUserId();  // e.g. "6624f1a3e4b0a1b2c3d4e5f6"
created.getTraceId(); // e.g. "c0a80101-..." — matches LogContext.TRACE_ID of the request
```

### Mapping to a DTO

To return audit details to clients, `MongoAuditDetailsMapper` converts a whole `AuditableDocument` into `AuditDetailsDto` (whose nested `DetailsDto` carries the same `userId` + `traceId` pair):

```java
AuditDetailsDto dto = mongoAuditDetailsMapper.toDto(doc);
dto.getCreatedBy().getUserId();    // same value as doc.getCreatedBy().getUserId()
dto.getLastModifiedBy().getTraceId();
```

## Notes

- **`userId` may dangle:** it's a plain string copy, not a reference — the user may have been deleted after the change.
- **Reflection is tolerant:** a missing/unreadable `'id'` property on the `UserDetails` subclass is logged as an error and otherwise ignored; the constructor never throws for it.
- **Trace context:** the no-arg path leaves `traceId` unset — only the `UserDetails` constructor reads `LogContext.TRACE_ID.find()`.

## See Also

- [AuditableDocument](AuditableDocument.md) — the document base holding `createdBy`/`lastModifiedBy` of this type
- [MongoAuditor](MongoAuditor.md) — builds this snapshot from the current authentication
- [MongoAuditDetailsMapper](../mapper/MongoAuditDetailsMapper.md) — maps audit details to `AuditDetailsDto`
- [Module README](../../../../../../README.md)
