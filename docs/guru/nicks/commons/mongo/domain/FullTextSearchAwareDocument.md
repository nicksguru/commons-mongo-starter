# FullTextSearchAwareDocument

`guru.nicks.commons.mongo.domain.FullTextSearchAwareDocument` — module `commons-mongo-starter`.

Abstract base document for ngram-based fuzzy full-text search: it extends `AuditableDocument` with two listener-maintained ngram fields and a `@Language` field. Extend it in an app `@Document` (implementing `getFullTextSearchDataSuppliers()`) and register an `AbstractFullTextSearchAwareDocumentListener` bean — the ngram fields then rebuild themselves on every save and `EnhancedMongoRepository#searchFullText(...)` searches them.

## Overview

- `fullTextSearchDataHighPriority` — short words + prefix ngrams; give it the higher weight in the Mongo text index.
- `fullTextSearchDataLowPriority` — infix ngrams; lower index weight.
- `documentLanguage` — `@Language`-annotated `String` (Mongo's special full-text index field, e.g. `EN`, `RU`), affecting stemming and stop words; see `MongoSearchLanguage` for valid values.
- `getFullTextSearchDataSuppliers()` (abstract) — suppliers of searchable text, e.g. property getters; `Object.toString()` is called on the values, nulls and blanks are skipped.
- Both ngram fields are `@ToString.Exclude` and `@JsonIgnore` on the suppliers (they're internal index data, not API surface).
- Declares no Mongo collection — it's a base class only (Lombok restrictions prevent the intended `abstract`-only design, hence the abstract class with no `@Document` collection).

## Quick Start

```java
import guru.nicks.commons.mongo.domain.FullTextSearchAwareDocument;
import guru.nicks.commons.mongo.domain.MongoSearchLanguage;
import jakarta.annotation.Nonnull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.List;
import java.util.function.Supplier;

@Data
@NoArgsConstructor
@SuperBuilder(toBuilder = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Document
public class BookDocument extends FullTextSearchAwareDocument<ObjectId> {

    private String title;
    private String author;

    @Override
    @Nonnull
    public List<Supplier<Object>> getFullTextSearchDataSuppliers() {
        return List.of(
                () -> title,
                () -> author,
                () -> MongoSearchLanguage.EN.name()); // sets a static language, if desired
    }

}
```

Saving via Spring Data (with the listener bean registered) fills the ngram fields; search with:

```java
Page<BookDocument> page = bookRepository.searchFullText(
        "hendrix", null, PageRequest.of(0, 20));
```

## Examples

### Choosing suppliers

Suppliers are evaluated on every save — return getters whose values you want searchable. Concatenate several values by supplying them separately (they're joined with spaces). The base class throws `NotImplementedException` from a default implementation, so overriding is mandatory.

```java
@Override
@Nonnull
public List<Supplier<Object>> getFullTextSearchDataSuppliers() {
    return List.of(
            () -> title,
            () -> title.getSubtitle(),   // null supplier values are skipped
            this::getAuthorName);
}
```

### Keeping the fields out of mappers and JSON

The ngram fields are maintained by the listener; never copy them from DTOs. Use `@IgnoreMongoFullTextSearchFields` on MapStruct mapper methods to ignore all three fields (`fullTextSearchDataHighPriority`, `fullTextSearchDataLowPriority`, `documentLanguage`).

## Notes

- **Spring Data saves only:** the fields are refreshed by `AbstractFullTextSearchAwareDocumentListener` on Mongo Spring events — raw driver writes leave them stale.
- **Size:** each ngram field is capped at 1 MB by the listener; a rough estimate is that 100 words yield 1000 ngrams (Mongo's own document limit is 16 MB).
- **Language per document:** `documentLanguage` must always be a string; when it's set, the document's own language overrides the query language in text search analysis.
- **`documentLanguage` is not `@JsonIgnore`:** unlike the two ngram fields, it participates in mapping normally (only the MapStruct meta-annotation excludes it).

## See Also

- [AbstractFullTextSearchAwareDocumentListener](../AbstractFullTextSearchAwareDocumentListener.md) — fills the two ngram fields on save
- [EnhancedMongoRepository](../repository/EnhancedMongoRepository.md) — `searchFullText` queries these fields
- [MongoSearchLanguage](MongoSearchLanguage.md) — valid values for `documentLanguage` and search languages
- [AuditableDocument](../audit/AuditableDocument.md) — the parent base class
- [IgnoreMongoFullTextSearchFields](../mapper/IgnoreMongoFullTextSearchFields.md) — MapStruct exclusion meta-annotation
- [Module README](../../../../../../README.md)
