# IgnoreMongoFullTextSearchFields

`guru.nicks.commons.mongo.mapper.IgnoreMongoFullTextSearchFields` — module `commons-mongo-starter`.

MapStruct meta-annotation which ignores the full-text search fields of `FullTextSearchAwareDocument` (`fullTextSearchDataHighPriority`, `fullTextSearchDataLowPriority`, `documentLanguage`) when mapping into it. These fields are maintained by the application on save (the FTS listener and your code), never copied from DTOs.

## Overview

- `@Target({ElementType.METHOD, ElementType.ANNOTATION_TYPE})`, `@Retention(RetentionPolicy.CLASS)` — compile-time MapStruct helper.
- Equivalent to three `@Mapping(target = ..., ignore = true)` declarations:
  - `fullTextSearchDataHighPriority`
  - `fullTextSearchDataLowPriority`
  - `documentLanguage`
- Composable with `IgnoreMongoAuditFields` and with your own meta-annotations.

## Quick Start

```java
import guru.nicks.commons.mongo.domain.FullTextSearchAwareDocument;
import guru.nicks.commons.mongo.mapper.IgnoreMongoFullTextSearchFields;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;

@Mapper(config = DefaultMapStructConfig.class) // your app's MapStruct config
public interface BookDtoMapper {

    @IgnoreMongoFullTextSearchFields
    void updateDocument(BookDto dto, @MappingTarget FullTextSearchAwareDocument<ObjectId> document);

}
```

## Examples

### Full "infrastructure fields" exclusion

Audit fields plus search fields in one method:

```java
import guru.nicks.commons.mongo.mapper.IgnoreMongoAuditFields;

@IgnoreMongoAuditFields
@IgnoreMongoFullTextSearchFields
BookDocument toDocument(BookDto dto);
```

Without the exclusion, MapStruct would try to map a DTO property of the same name or report an unmapped target property — both wrong, because the listener overwrites the ngram fields on every save anyway.

## Notes

- **`documentLanguage` is excluded too:** although it's not listener-managed (your code sets it, often from `MongoSearchLanguage`), it belongs to the search index configuration and should not come from DTOs.
- **Compile-time only:** `RetentionPolicy.CLASS` — the annotation never reaches runtime reflection.
- **Listener wins regardless:** even if a mapper did copy something into the ngram fields, `AbstractFullTextSearchAwareDocumentListener` would overwrite them on the next save — but keeping them ignored avoids misleading unmapped-target warnings.

## See Also

- [IgnoreMongoAuditFields](IgnoreMongoAuditFields.md) — the companion meta-annotation for audit fields
- [FullTextSearchAwareDocument](../domain/FullTextSearchAwareDocument.md) — the fields being ignored
- [AbstractFullTextSearchAwareDocumentListener](../AbstractFullTextSearchAwareDocumentListener.md) — rewrites the ngram fields on save
- [Module README](../../../../../../README.md)
