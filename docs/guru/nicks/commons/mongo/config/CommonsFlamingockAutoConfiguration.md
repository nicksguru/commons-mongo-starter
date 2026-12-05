# CommonsFlamingockAutoConfiguration

`guru.nicks.commons.mongo.config.CommonsFlamingockAutoConfiguration` — module `commons-mongo-starter`.

Flamingock integration for MongoDB: registers the target system applying DB migrations to the primary `MongoTemplate`'s database, plus the Mongo audit store recording which change units were applied. Included automatically via the starter's `AutoConfiguration.imports`.

## Overview

- `DEFAULT_MONGO_TARGET_SYSTEM = "mongodb-target-system"` — ID of the target system, also referenced by `@TargetSystem` on change units.
- `mongoFlamingockTargetSystem(MongoTemplate)` — a `MongoDBSpringDataTargetSystem` bound to the `@Primary` Mongo template (`@ConditionalOnMissingBean`).
- `mongoFlamingockAuditStore(MongoDBSpringDataTargetSystem)` — `MongoDBSyncAuditStore.from(targetSystem)`; despite its name, the 'sync' store accepts the Spring Data target system (both wrap the same `MongoClient` and database).
- Both beans are replaceable — each is `@ConditionalOnMissingBean`.

## Quick Start

The starter wires the target system and audit store; the app must additionally enable Flamingock and point it at the package holding change units:

```java
// imports: @EnableFlamingock / @Stage come from the Flamingock dependency

@EnableFlamingock(stages = @Stage(location = "com.myapp.mongo.changes"))
@SpringBootApplication
public class Application {
}
```

```java
import guru.nicks.commons.mongo.config.CommonsFlamingockAutoConfiguration;
import io.flamingock.api.annotations.TargetSystem;

@TargetSystem(CommonsFlamingockAutoConfiguration.DEFAULT_MONGO_TARGET_SYSTEM)
public class _001__CreateIndexes {
    // change unit code
}
```

## Examples

### Naming change units

Change unit files must be named `_ORDER__CHANGE-NAME` — the order is extracted from the filename. Once applied anywhere, they must never be renamed or edited; instead, create a new change unit.

```
com/myapp/mongo/changes/
  _001__CreateUserIndexes.java
  _002__AddStatusField.java
```

### Custom target system

To migrate a database other than the primary template's, define your own beans — the auto-configured ones back off:

```java
import io.flamingock.store.mongodb.sync.MongoDBSyncAuditStore;
import io.flamingock.targetsystem.mongodb.springdata.MongoDBSpringDataTargetSystem;
import org.springframework.context.annotation.Bean;
import org.springframework.data.mongodb.core.MongoTemplate;

@Bean
public MongoDBSpringDataTargetSystem myTargetSystem(MongoTemplate sharedMongoTemplate) {
    return new MongoDBSpringDataTargetSystem("my-target-system", sharedMongoTemplate);
}

@Bean
public MongoDBSyncAuditStore myAuditStore(MongoDBSpringDataTargetSystem myTargetSystem) {
    return MongoDBSyncAuditStore.from(myTargetSystem);
}
```

## Notes

- **Stage location must be a literal package name**, NOT a placeholder like `${app.rootPackage}`: the `flamingock-processor` bakes it into the generated metadata as-is, and the runner (with strict stage mapping enabled) fails to map change units to stages when the placeholder is unresolved.
- **Migrations run after all beans are initialized** — other beans must NOT rely on migration results in `@PostConstruct` (e.g. an index created by a change unit is not guaranteed to exist while beans start up).
- **Immutable history:** applied change units are append-only; renaming or editing them breaks audit verification.

## See Also

- [CommonsMongoAutoConfiguration](CommonsMongoAutoConfiguration.md) — the Mongo wiring this configuration builds upon
- [Module README](../../../../../../README.md)
