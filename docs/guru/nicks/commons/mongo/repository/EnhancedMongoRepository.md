# EnhancedMongoRepository

`guru.nicks.commons.mongo.repository.EnhancedMongoRepository` — module `commons-mongo-starter`.

All-in-one base interface for Spring Data MongoDB repositories: `MongoRepository` plus QueryDSL predicate execution plus this module's extras — throwing `getById`, ngram-based full-text search, filter-driven search with collation, order-preserving ID fetch, cursor streams, partial updates and atomic insert-if-absent. Extend it in your app instead of `MongoRepository` when you want these capabilities in one place.

## Overview

- Four type parameters: `T` document type (must implement `Persistable<ID>`), `ID` primary key type, `E` runtime exception thrown on `getById` misses, `F` filter type (pass `Void` when no filtering is needed).
- `getById(ID)` throws the repository's exception type `E` (fresh instance per miss); `findAllByIdPreserveOrder(Iterable<ID>)` returns documents in request order.
- `searchFullText(String, MongoSearchLanguage, Pageable)` — fuzzy ngram search over documents whose ngram fields are maintained by an `AbstractFullTextSearchAwareDocumentListener` bean.
- `findByFilter(F, Pageable)` with abstract `convertToSearchPredicate(F)` — translate an app filter into a QueryDSL `Predicate` + `Collation`, executed as a raw (collation-aware) query.
- `findAllBy()` / `findAllAsStream()` — DB-cursor streaming (cheaper than `findAll()`); `findAllIds()` — `_id`-only projection.
- `insertIfAbsent(T)` — atomic `$setOnInsert` upsert that never modifies an existing document; `updatePartially(...)` and `createFullDocumentUpdate(...)` build `$set`-style updates for low-level writes.
- Also extends `QuerydslPredicateExecutor<T>`; helpers `andIfNotNull(...)` / `andIfNotBlank(...)` compose conditional `BooleanBuilder` predicates, and static `assignAuditData(AuditableDocument)` fills audit fields for writes that bypass listeners.

## Quick Start

Declare a document and a repository (the exception type needs an argumentless constructor — validated at startup):

```java
import guru.nicks.commons.mongo.audit.AuditableDocument;
import guru.nicks.commons.mongo.repository.EnhancedMongoRepository;
import org.bson.types.ObjectId;

public class UserDocument extends AuditableDocument<ObjectId> {

    private String username;

}

public class UserNotFoundException extends RuntimeException {
}

public interface UserRepository extends
        EnhancedMongoRepository<UserDocument, ObjectId, UserNotFoundException, Void> {
}
```

```java
// throws UserNotFoundException when the ID is missing
UserDocument user = userRepository.getById(id);
```

## Examples

### Throwing getById and order-preserving batch fetch

`getById(ID)` throws `E` when the document is absent (the exception is constructed via a cached factory, one fresh instance per miss). `findAllByIdPreserveOrder(Iterable<ID>)` fixes the ordering gap of `findAllById(Iterable)` — results come back in exactly the order the IDs were listed, missing IDs are simply skipped.

```java
UserDocument user = userRepository.getById(id);

List<UserDocument> inRequestOrder = userRepository
        .findAllByIdPreserveOrder(List.of(id3, id1, id2));
// -> [doc3, doc1, doc2]
```

### Full-text search

`searchFullText(String, MongoSearchLanguage, Pageable)` tokenizes the query the same way `AbstractFullTextSearchAwareDocumentListener` tokenizes documents on save (words shorter than the minimum ngram length are kept, stop words dropped, then prefix + infix ngrams joined with spaces) and runs a `TextQuery` sorted by score. Pass `null` as language to use the default one; results are most relevant first.

```java
import guru.nicks.commons.mongo.domain.MongoSearchLanguage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

Page<UserDocument> page = userRepository.searchFullText(
        "hendrix", MongoSearchLanguage.EN, PageRequest.of(0, 20));
```

### Filter search with collation

Implement `convertToSearchPredicate(F)` to translate your filter into a QueryDSL `Predicate` plus the `Collation` to compare strings with (for example `Collation.simple()` or `MongoConstants.COLLATION_IGNORING_CASE_AND_DIACRITICS`). Returning `Optional.empty()` makes `findByFilter(F, Pageable)` fall back to a plain `findAll(Pageable)`. Avoid regexes — they don't use indexes and are not collation-aware. A non-default collation requires indexes created with the same locale and strength.

```java
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Predicate;
import org.apache.commons.lang3.tuple.Pair;
import org.springframework.data.mongodb.core.query.Collation;

import java.util.Optional;

@Override
public Optional<Pair<Predicate, Collation>> convertToSearchPredicate(UserFilter filter) {
    if (filter == null) {
        return Optional.empty();
    }

    QUserDocument user = QUserDocument.userDocument;
    BooleanBuilder where = new BooleanBuilder();
    andIfNotBlank(() -> filter.getUsername(), where, user.username::eq);

    return Optional.of(Pair.of(where, MongoConstants.COLLATION_IGNORING_CASE_AND_DIACRITICS));
}
```

```java
Page<UserDocument> page = userRepository.findByFilter(filter, PageRequest.of(0, 20));
```

### Conditional QueryDSL predicates

`andIfNotNull(Supplier, BooleanBuilder, Function)` adds a condition only when the value is non-null; `andIfNotBlank(Supplier, BooleanBuilder, Function)` — only when the string is not blank. Values are supplied via `Supplier` because Spring Data's invocation handler rejects plain `null` arguments on repository methods.

```java
BooleanBuilder where = new BooleanBuilder();
andIfNotNull(() -> filter.getStatus(), where, user.status::eq);
andIfNotBlank(() -> filter.getUsername(), where, user.username::containsIgnoreCase);
```

### Streaming all documents

`findAllBy()` (alias `findAllAsStream()`) streams via the DB cursor — faster than pagination, less memory than `findAll()`. Always use try-with-resources. `findAllIds()` is a derived query returning projection documents where only `_id` is set (its concrete type varies — use `Object.toString()`).

```java
import org.bson.Document;

try (Stream<UserDocument> stream = userRepository.findAllBy()) {
    stream.forEach(this::process);
}

try (Stream<Document> ids = userRepository.findAllIds()) {
    ids.map(doc -> doc.get(UNDERSCORE_ID))
            .map(Object::toString)
            .forEach(this::processId);
}
```

### Partial and full-document updates

`updatePartially(Class, Map)` updates only the listed fields (the map must also carry `'id'` or `'_id'` — it is converted via the Mongo converter into a `$set` command). `createFullDocumentUpdate(Object)` returns the same `Pair<Query, Update>` for use with `BulkOperations` and similar low-level APIs.

```java
userRepository.updatePartially(UserDocument.class, Map.of(
        "id", userId,
        "username", "new-name"));
```

### Atomic insert-if-absent

`insertIfAbsent(T)` is MongoDB's canonical insert-if-absent idiom: an `upsert` whose only update operator is `$setOnInsert`. An existing document is matched but never written, so it is fully preserved. Requires the ID to be set; entity lifecycle callbacks (`BeforeConvert`/`BeforeSave`) don't run for update-statement writes, so assign audit fields beforehand.

```java
EnhancedMongoRepository.assignAuditData(doc);

boolean inserted = userRepository.insertIfAbsent(doc);
// false = a document with the same ID already existed, doc was not written
```

### Audit data for writes bypassing listeners

Static `assignAuditData(AuditableDocument)` does what the Spring auditing listener does — and additionally fills `createdDate`/`createdBy` even when the primary key is set manually (Spring skips that). Needed for `BulkOperations` and other low-level writes; `lastModifiedDate` is always set, creators are assigned but never overwritten.

```java
import guru.nicks.commons.mongo.repository.EnhancedMongoRepository;

BulkOperations bulkOps = mongoTemplate.bulkOps(BulkOperations.BulkMode.ORDERED, UserDocument.class);
docs.forEach(doc -> {
    EnhancedMongoRepository.assignAuditData(doc);
    bulkOps.replaceOne(new Query(Criteria.where("_id").is(doc.getId())), doc,
            new FindAndReplaceOptions().upsert());
});
bulkOps.execute();
```

### Introspection helpers

- `getDocumentClass()` / `getExceptionClass()` resolve `T` and `E` from the materialized generics.
- `getLowLevelFieldName(Class, String)` maps a document property name (e.g. a Lombok `Fields` constant) to the real DB field name, honoring `@Field` — for hand-written queries.
- `getMongoTemplate()` / `getMongoMappingContext()` fetch beans from the application context; `getLog()` returns a logger named after the target class (proxy-safe).

```java
String dbField = userRepository.getLowLevelFieldName(
        UserDocument.class, UserDocument.Fields.username);
```

## Notes

- **Startup validation:** generics must be materialized directly on the repository interface (an intermediate subinterface must override `getDocumentClass()`), and `E` must have an argumentless constructor — both are verified eagerly by `EnhancedMongoRepositoryValidator` at context refresh. `convertToSearchPredicate(F)` is enforced by Spring Data query derivation instead.
- **Full-text search prerequisites:** `searchFullText(...)` needs a bean of type `AbstractFullTextSearchAwareDocumentListener` in the context (the starter does not register one — your app provides it, supplying the `NgramUtilsConfig`). Collation does not work for full-text search.
- **Collation in `findByFilter`:** indexes must be created with the same locale and strength as the returned `Collation`, otherwise the default collation applies.
- **Transactions:** MongoDB ACID transactions work with `@Transactional(MongoConstants.TRANSACTION_MANAGER_BEAN)` provided a `MongoTransactionManager` bean is defined.
- **`findAllBy()`** must be closed — wrap in try-with-resources; prefer it over `findAll()` for large collections.
- **`createFullDocumentUpdate(Object)`** throws `IllegalArgumentException` when the source has neither `'_id'` nor `'id'`; for `Map` sources the stale `'_class'` is removed so the target type is preserved.

## See Also

- [AbstractFullTextSearchAwareDocumentListener](../AbstractFullTextSearchAwareDocumentListener.md) — maintains the ngram fields `searchFullText` searches
- [EnhancedMongoRepositoryValidator](../EnhancedMongoRepositoryValidator.md) — fail-fast startup checks for repositories extending this interface
- [AuditableDocument](../audit/AuditableDocument.md) — the `Persistable` document base this interface's `assignAuditData` expects
- [MongoConstants](../domain/MongoConstants.md) — transaction manager bean names, collation ignoring case and diacritics
- [MongoSearchLanguage](../domain/MongoSearchLanguage.md) — languages accepted by `searchFullText`
- [CommonsMongoAutoConfiguration](../config/CommonsMongoAutoConfiguration.md) — registers the startup validator for this interface
- [Module README](../../../../../../README.md)
- Cucumber tests: [EnhancedMongoRepository.feature](../../../../../../src/test/resources/cucumber/EnhancedMongoRepository.feature)
