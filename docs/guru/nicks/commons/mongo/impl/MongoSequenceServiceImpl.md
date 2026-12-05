# MongoSequenceServiceImpl

`guru.nicks.commons.mongo.impl.MongoSequenceServiceImpl` — module `commons-mongo-starter`.

Mongo implementation of `MongoSequenceService`: generates the next value of a named sequence with a single atomic `findAndModify` + `$inc` + upsert on a `SequenceDocument`. Constructor-injected with the `MongoTemplate`; register it as a bean in your app.

## Overview

- `generateNextValue(String sequenceName)` — matches the `SequenceDocument` by `_id` (the sequence name), increments `value` by 1, returns the new value (`returnNew(true).upsert(true)`); values start at 1.
- One network round trip per call; atomic even across concurrent callers — each caller gets a distinct value.
- Works against the `sequences` collection (`SequenceDocument.MONGO_COLLECTION`).
- Not registered by the auto-configuration (the starter leaves bean definitions to the app, like transaction managers).

## Quick Start

```java
import guru.nicks.commons.mongo.impl.MongoSequenceServiceImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;

@Configuration
public class SequenceConfig {

    @Bean
    public MongoSequenceServiceImpl mongoSequenceService(MongoTemplate mongoTemplate) {
        return new MongoSequenceServiceImpl(mongoTemplate);
    }

}
```

```java
long next = mongoSequenceService.generateNextValue("order-number"); // 1 on first call
```

## Examples

### Using with a multi-tenant template

The implementation simply uses the `MongoTemplate` it is given — for multi-tenant apps, inject the tenant-aware template; for non-multi-tenant data, use the shared one (`MongoConstants.SHARED_MONGO_TEMPLATE_BEAN`):

```java
@Bean
public MongoSequenceServiceImpl sharedSequenceService(
        @Qualifier(MongoConstants.SHARED_MONGO_TEMPLATE_BEAN) MongoTemplate sharedMongoTemplate) {
    return new MongoSequenceServiceImpl(sharedMongoTemplate);
}
```

### Under the hood

```java
SequenceDocument doc = mongoTemplate.findAndModify(
        new Query(Criteria.where(UNDERSCORE_ID).is(sequenceName)),
        new Update().inc(SequenceDocument.Fields.value, 1),
        new FindAndModifyOptions().returnNew(true).upsert(true),
        SequenceDocument.class);
return doc.getValue();
```

## Notes

- **Unique `_id` index is crucial:** per the MongoDB `findAndModify` documentation, to avoid upsert duplicates the query field (`_id` here) must be uniquely indexed — `_id` is unique by default, so keep relying on it; indexes for the collection are created by DB migrations.
- **Defensive fallback:** with `upsert + returnNew` the returned document is never null, but the code still returns `1` in that (theoretical) case.
- **Audit fields on counters:** every increment rewrites the `SequenceDocument`, refreshing its `lastModifiedDate`/`lastModifiedBy` via the auditing listener.

## See Also

- [MongoSequenceService](../service/MongoSequenceService.md) — the interface to depend on in app code
- [SequenceDocument](../domain/SequenceDocument.md) — the stored document: ID = sequence name, `value` = counter
- [MongoConstants](../domain/MongoConstants.md) — bean qualifiers for tenant/shared templates
- [Module README](../../../../../../README.md)
