# IgnoreMongoAuditFields

`guru.nicks.commons.mongo.mapper.IgnoreMongoAuditFields` — module `commons-mongo-starter`.

MapStruct meta-annotation which ignores the four audit fields of `AuditableDocument` (`createdDate`, `createdBy`, `lastModifiedDate`, `lastModifiedBy`) when mapping into it. Put it on mapper methods (or compose it into other meta-annotations) so the fields are filled by auditing on save, never copied from DTOs.

## Overview

- `@Target({ElementType.METHOD, ElementType.ANNOTATION_TYPE})`, `@Retention(RetentionPolicy.CLASS)` — a compile-time MapStruct helper, invisible at runtime.
- Equivalent to four `@Mapping(target = ..., ignore = true)` declarations:
  - `createdDate`
  - `createdBy`
  - `lastModifiedDate`
  - `lastModifiedBy`
- Composable: usable as a meta-annotation on your own aggregated mapping annotations.

## Quick Start

```java
import guru.nicks.commons.mongo.audit.AuditableDocument;
import guru.nicks.commons.mongo.mapper.IgnoreMongoAuditFields;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;

@Mapper(config = DefaultMapStructConfig.class) // your app's MapStruct config
public interface UserDtoMapper {

    @IgnoreMongoAuditFields
    void updateDocument(UserDto dto, @MappingTarget AuditableDocument<ObjectId> document);

}
```

## Examples

### Combining with the FTS exclusion

Documents extending `FullTextSearchAwareDocument` need both meta-annotations on one method — annotations accumulate:

```java
import guru.nicks.commons.mongo.mapper.IgnoreMongoFullTextSearchFields;

@IgnoreMongoAuditFields
@IgnoreMongoFullTextSearchFields
BookDocument toDocument(BookDto dto);
```

### Custom aggregated annotation

```java
import guru.nicks.commons.mongo.mapper.IgnoreMongoAuditFields;
import org.mapstruct.MapperConfig;

@IgnoreMongoAuditFields
@MapperConfig
public @interface NoInfraFieldsMapping {
}
```

## Notes

- **Runtime retention is CLASS:** the annotation is consumed by the MapStruct annotation processor; don't try to read it reflectively.
- **Direction matters:** it only makes sense on methods writing INTO documents (`toDocument`, `updateDocument` targets). On the reverse direction (document → DTO) the source audit fields are simply not mapped.
- **Why ignore:** the four fields are owned by Spring Data auditing (`MongoAuditor` + `mongoAuditDateTimeProvider`) — copying values from a DTO would corrupt the audit trail and fight with cascade saves / `EnhancedMongoRepository.assignAuditData(...)`.

## See Also

- [IgnoreMongoFullTextSearchFields](IgnoreMongoFullTextSearchFields.md) — the companion meta-annotation for search fields
- [AuditableDocument](../audit/AuditableDocument.md) — the fields being ignored
- [MongoAuditDetailsMapper](MongoAuditDetailsMapper.md) — the mapper that DOES expose audit details to DTOs
- [Module README](../../../../../../README.md)
