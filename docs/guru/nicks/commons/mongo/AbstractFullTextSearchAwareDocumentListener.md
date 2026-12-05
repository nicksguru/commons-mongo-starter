# AbstractFullTextSearchAwareDocumentListener

`guru.nicks.commons.mongo.AbstractFullTextSearchAwareDocumentListener` — module `commons-mongo-starter`.

Abstract Mongo event listener which, before a `FullTextSearchAwareDocument` is saved, computes its ngram fields (`getFullTextSearchDataHighPriority()` / `getFullTextSearchDataLowPriority()`) from the values of `getFullTextSearchDataSuppliers()`. Register an app subclass as a bean to enable ngram-based fuzzy full-text search for your documents; `EnhancedMongoRepository#searchFullText(String, MongoSearchLanguage, Pageable)` also relies on this bean being present.

## Overview

- Extends `AbstractMongoEventListener<FullTextSearchAwareDocument<?>>`, reacting to `BeforeConvertEvent`.
- Joins the suppliers' values (skipping null suppliers, null values and blank strings, joining with spaces), then builds:
  - high-priority data — short words (< minimum ngram length, minus English stop words when morph analysis is on) plus prefix ngrams (`NgramUtils.Mode.PREFIX`);
  - low-priority data — infix ngrams (`NgramUtils.Mode.INFIX`).
- Truncates both fields to `MAX_FULL_TEXT_SEARCH_DATA_LENGTH` (1 MB — a safety margin against the 16 MB Mongo document limit).
- Word/ngram generation honors the `NgramUtilsConfig` returned by the abstract `getNgramUtilsConfig()` (accent reduction, morphology, length caps).
- Works only when documents are saved via Spring Data — it's based on Mongo Spring events.

## Quick Start

```java
import guru.nicks.commons.mongo.AbstractFullTextSearchAwareDocumentListener;
import guru.nicks.commons.utils.text.NgramUtilsConfig;
import org.springframework.stereotype.Component;

@Component
public class UserDocumentFtsListener extends AbstractFullTextSearchAwareDocumentListener {

    @Override
    public NgramUtilsConfig getNgramUtilsConfig() {
        return NgramUtilsConfig.DEFAULT;
    }

}
```

Then declare search data sources on the document:

```java
public class UserDocument extends FullTextSearchAwareDocument<ObjectId> {

    private String username;

    @Override
    @Nonnull
    public List<Supplier<Object>> getFullTextSearchDataSuppliers() {
        return List.of(() -> username);
    }

}
```

## Examples

### Choosing the config

The returned `NgramUtilsConfig` controls both indexing (this listener) and query tokenization (`EnhancedMongoRepository#searchFullText`). Return a shared instance, the default one, or an anonymous subclass with overridden knobs (all interface methods have defaults):

```java
@Override
public NgramUtilsConfig getNgramUtilsConfig() {
    return new NgramUtilsConfig() {
        @Override
        public boolean isReduceAccents() {
            return true; // 'TêSt' tokenizes as 'test'
        }
    };
}
```

### What lands in the ngram fields

High-priority data holds the words too short to produce ngrams (so they aren't lost) followed by prefix ngrams — prefix matches rank above infix ones at search time. Low-priority data holds infix ngrams. Both are single space-joined strings stored on the document; create Mongo text indexes spanning them for `searchFullText` to work.

```java
// for username 'Jimi' with default config, roughly:
// fullTextSearchDataHighPriority = "jim jimi"
// fullTextSearchDataLowPriority  = "imi"
```

## Notes

- **Spring Data saves only:** raw driver writes never trigger the listener, so the ngram fields silently go stale.
- **Field length cap:** each ngram field is capped at `MAX_FULL_TEXT_SEARCH_DATA_LENGTH` = 1,048,576 bytes (`Math.toIntExact(DataSize.ofMegabytes(1).toBytes())`), not Mongo's 16 MB document limit. A rough estimate: 100 words yield 1000 ngrams.
- **Bean presence is mandatory for search:** `searchFullText` looks up a bean of this type in the application context to reuse `getNgramUtilsConfig()` — without such a bean, searching fails.
- **Logging:** logs one `info` line per save (`Rebuilt FTS ngrams for [<class>] ID '<id>'`), switching to `trace` with the full field contents when trace logging is enabled.

## See Also

- [FullTextSearchAwareDocument](domain/FullTextSearchAwareDocument.md) — the document base this listener processes
- [EnhancedMongoRepository](repository/EnhancedMongoRepository.md) — `searchFullText` consumes this bean's config
- [IgnoreMongoFullTextSearchFields](mapper/IgnoreMongoFullTextSearchFields.md) — keeps MapStruct mappers away from the listener-managed fields
- [Module README](../../../../../README.md)
