# MongoConstants

`guru.nicks.commons.mongo.domain.MongoConstants` — module `commons-mongo-starter`.

Utility class holding the starter's well-known bean names and search-related constants: transaction manager/template bean names for Mongo (and for the optional 'shared' non-multi-tenant database), a collation ignoring case and diacritics, and full-text search language tuning. Reference these constants instead of hard-coding bean names or collation setups.

## Overview

- Transaction bean names: `TRANSACTION_MANAGER_BEAN` = `"mongoTransactionManager"`, `TRANSACTION_TEMPLATE_BEAN` = `"mongoTransactionTemplate"`.
- Shared (non-multi-tenant) database bean names: `SHARED_MONGO_TEMPLATE_BEAN` = `"sharedMongoTemplate"`, `SHARED_TRANSACTION_MANAGER_BEAN` = `"sharedMongoTransactionManager"`, `SHARED_TRANSACTION_TEMPLATE_BEAN` = `"sharedMongoTransactionTemplate"`, `SHARED_DATABASE_FACTORY_BEAN` = `"sharedMongoDatabaseFactory"`.
- `COLLATION_IGNORING_CASE_AND_DIACRITICS` — `Collation.of(Locale.FRENCH).strength(Collation.ComparisonLevel.primary())` (strength 1 coalesces diacritics: 'â' == 'a'), plus the same as a JSON string for collection creation.
- `INTERNAL_PAGE_SIZE` = 500 — recommended cursor batch size for internal (not UI-facing) streamed aggregations to avoid OOM.
- `MAX_SEARCH_LANGUAGES_TO_TRY` = 2 and `FALLBACK_SEARCH_LANGUAGE` = `MongoSearchLanguage.EN` — recommended full-text search strategy.

## Quick Start

```java
import guru.nicks.commons.mongo.domain.MongoConstants;
import org.springframework.transaction.annotation.Transactional;

@Transactional(MongoConstants.TRANSACTION_MANAGER_BEAN) // never rely on bare @Transactional
public void moveDocuments() {
    // Mongo ACID transaction
}
```

## Examples

### Collation for human-oriented search

Strength 1 ignores both case and diacritics (strength 2 would ignore case only). Apply it explicitly per search — otherwise the default binary collation is used. Using it also requires indexes created with the same locale and strength.

```java
import guru.nicks.commons.mongo.domain.MongoConstants;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.data.mongodb.core.query.Query;

Query query = new Query(Criteria.where("name").is(userName));
query.collation(MongoConstants.COLLATION_IGNORING_CASE_AND_DIACRITICS);
```

The JSON twin is meant for collection creation (making all string indexes and queries default to this collation, MySQL-VARCHAR-style):

```java
// MongoDB shell:
db.createCollection("users", {collation: {"locale": "fr", "strength": 1}})
```

### Transactions on the shared (non-multi-tenant) database

```java
@Transactional(transactionManager = MongoConstants.SHARED_TRANSACTION_MANAGER_BEAN)
public void updateSharedData() {
    sharedMongoTemplate.save(doc); // inject with @Qualifier(MongoConstants.SHARED_MONGO_TEMPLATE_BEAN)
}
```

### Safe streamed aggregations

```java
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOptions;

Aggregation agg = Aggregation.newAggregation(matchStage)
        .withOptions(AggregationOptions.builder()
                .cursorBatchSize(MongoConstants.INTERNAL_PAGE_SIZE)
                .build());
```

## Notes

- **Bean names, not beans:** the auto-configuration deliberately creates no transaction managers/templates (projects differ in multi-tenancy and JPA/Mongo mixes) — the constants name the beans your app is expected to define.
- **Don't override collection-default collation when case matters:** `COLLATION_IGNORING_CASE_AND_DIACRITICS_JSON` also affects URLs and foreign keys — at least one case-sensitive string field in a collection means you must NOT make this collation the collection default.
- **Full-text search fallback:** `MAX_SEARCH_LANGUAGES_TO_TRY` counts user-provided languages only; the extra fallback attempt on `FALLBACK_SEARCH_LANGUAGE` (`EN`) comes on top.

## See Also

- [MongoSearchLanguage](MongoSearchLanguage.md) — languages for full-text search
- [EnhancedMongoRepository](../repository/EnhancedMongoRepository.md) — `convertToSearchPredicate` returns collations, e.g. `COLLATION_IGNORING_CASE_AND_DIACRITICS`
- [CommonsMongoAutoConfiguration](../config/CommonsMongoAutoConfiguration.md) — why transaction beans are left to the app
- [MyMongoProperties](MyMongoProperties.md) — connection properties for the primary database
- [Module README](../../../../../../README.md)
