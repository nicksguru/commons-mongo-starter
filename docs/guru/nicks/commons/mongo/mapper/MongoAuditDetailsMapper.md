# MongoAuditDetailsMapper

`guru.nicks.commons.mongo.mapper.MongoAuditDetailsMapper` — module `commons-mongo-starter`.

MapStruct mapper exposing a document's audit details as `AuditDetailsDto` (a record from the `rest-dto` module with nested `DetailsDto(userId, traceId)`). Useful for "who changed this record" API responses. Registered as a bean by `CommonsMongoAutoConfiguration`.

## Overview

- `@Mapper(config = DefaultMapStructConfig.class)` — follows the commons' default MapStruct configuration.
- Single method: `AuditDetailsDto toDto(AuditableDocument<?> source)`.
- MapStruct derives the mapping: `createdBy`/`lastModifiedBy` (`AuditDetailsDocument`: `userId` + `traceId`) map by name into the nested `DetailsDto` records; creation/modification dates have no counterpart in the DTO.
- Auto-configuration creates it via `Mappers.getMapper(MongoAuditDetailsMapper.class)` — replaceable (`@ConditionalOnMissingBean`).

## Quick Start

```java
import guru.nicks.commons.mongo.mapper.MongoAuditDetailsMapper;
import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Service
public class AuditInfoService {

    private final MongoAuditDetailsMapper mongoAuditDetailsMapper;

    public AuditDetailsDto auditInfoOf(UserDocument user) {
        return mongoAuditDetailsMapper.toDto(user);
    }

}
```

Or without Spring DI:

```java
MongoAuditDetailsMapper mapper = Mappers.getMapper(MongoAuditDetailsMapper.class);
```

## Examples

### What the mapping produces

```java
AuditDetailsDto dto = mongoAuditDetailsMapper.toDto(userDocument);

dto.getCreatedBy().getUserId();         // == userDocument.getCreatedBy().getUserId()
dto.getCreatedBy().getTraceId();        // == userDocument.getCreatedBy().getTraceId()
dto.getLastModifiedBy().getUserId();    // null when the document was never modified
```

Null audit fields (no authenticated `UserDetails` at save time) map to `null` nested DTOs.

## Notes

- **Input is the whole document:** the parameter is `AuditableDocument<?>`, so any document extending the audit base (including `FullTextSearchAwareDocument` subclasses) can be passed.
- **Only by/who data is exposed:** the DTO intentionally has no date fields — it answers "who", not "when".
- **DI vs static:** the auto-configured bean is the same `Mappers.getMapper(...)` instance — inject the interface rather than calling `Mappers` yourself for testability.

## See Also

- [AuditDetailsDocument](../audit/AuditDetailsDocument.md) — the source data (`userId` + `traceId`)
- [AuditableDocument](../audit/AuditableDocument.md) — the mapped document base
- [IgnoreMongoAuditFields](IgnoreMongoAuditFields.md) — the reverse direction (DTO → document) must skip these fields
- [CommonsMongoAutoConfiguration](../config/CommonsMongoAutoConfiguration.md) — registers the mapper bean
- [Module README](../../../../../../README.md)
