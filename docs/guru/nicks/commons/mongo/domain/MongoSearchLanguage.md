# MongoSearchLanguage

`guru.nicks.commons.mongo.domain.MongoSearchLanguage` — module `commons-mongo-starter`.

Enum of the languages MongoDB full-text search supports (per the official text-search languages list), plus helpers to derive search languages from an `Accept-Language` HTTP header. Use it to pick the analysis language for `EnhancedMongoRepository#searchFullText(...)` and as valid values for `FullTextSearchAwareDocument`'s `@Language` field.

## Overview

- 15 members: `DA`, `DE`, `EN`, `ES`, `FI`, `FR`, `HU`, `IT`, `NB`, `NL`, `PT`, `RO`, `RU`, `SV`, `TR` (Danish, German, English, Spanish, Finnish, French, Hungarian, Italian, Norwegian Bokmål, Dutch, Portuguese, Romanian, Russian, Swedish, Turkish).
- `DEFAULT_SEARCH_LANGUAGE` — unmodifiable `EnumSet` containing `EN`.
- `LOCALE_TO_MONGO` — static unmodifiable map from `Locale` to enum member (`@Getter`).
- `parseAcceptLanguageHttpHeader(String)` — parses header values like `ja,en;q=0.4` into enum members ordered by weight; unknown locales are skipped; blank/missing header or no match yields `DEFAULT_SEARCH_LANGUAGE`.

## Quick Start

```java
import guru.nicks.commons.mongo.domain.MongoSearchLanguage;
import org.springframework.data.domain.PageRequest;

Set<MongoSearchLanguage> languages = MongoSearchLanguage
        .parseAcceptLanguageHttpHeader("de-DE,fr;q=0.8");
// -> [DE, FR] — ordered by the header's weights

Page<BookDocument> page = bookRepository.searchFullText(
        "der mann", languages.iterator().next(), PageRequest.of(0, 20));
```

## Examples

### Fallback strategy for multi-language search

`MongoConstants` recommends trying at most `MAX_SEARCH_LANGUAGES_TO_TRY` (2) user-provided languages, then falling back to `FALLBACK_SEARCH_LANGUAGE` (`EN`):

```java
Set<MongoSearchLanguage> languages = MongoSearchLanguage
        .parseAcceptLanguageHttpHeader(request.getHeader("Accept-Language")); // never empty

List<MongoSearchLanguage> toTry = languages.stream()
        .limit(MongoConstants.MAX_SEARCH_LANGUAGES_TO_TRY)
        .collect(Collectors.toList());
toTry.add(MongoConstants.FALLBACK_SEARCH_LANGUAGE);
```

### Document language field

Enum names are exactly the strings Mongo expects in a `@Language` field:

```java
book.setDocumentLanguage(MongoSearchLanguage.RU.name());
```

## Notes

- **Header parsing tolerates blanks:** a `null`/empty header returns `DEFAULT_SEARCH_LANGUAGE` instead of throwing; the returned set is unmodifiable.
- **Locale matching is language-level:** `Locale.forLanguageTag(it.name())` maps enum names to locales, so `de-DE` in the header matches `DE` via `Locale.filter`.
- **Not for collation:** this enum controls text-search linguistic analysis (stemming, stop words), not string comparison — see `MongoConstants.COLLATION_IGNORING_CASE_AND_DIACRITICS` for collation.

## See Also

- [FullTextSearchAwareDocument](FullTextSearchAwareDocument.md) — document field consuming these language codes
- [EnhancedMongoRepository](../repository/EnhancedMongoRepository.md) — `searchFullText` accepts this enum
- [MongoConstants](MongoConstants.md) — `MAX_SEARCH_LANGUAGES_TO_TRY` / `FALLBACK_SEARCH_LANGUAGE`
- [Module README](../../../../../../README.md)
