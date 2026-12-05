# CommonsMongoAutoConfiguration

`guru.nicks.commons.mongo.config.CommonsMongoAutoConfiguration` — module `commons-mongo-starter`.

The starter's main auto-configuration: it wires the Mongo database factory, enables document auditing, constraint validation and cascade saves, installs UUID/date/decimal conversions, and validates enhanced repositories at startup. Included automatically via `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`; no `@Enable...` annotation is needed in the app beyond Flamingock (see `CommonsFlamingockAutoConfiguration`).

## Overview

- `@EnableMongoAuditing(auditorAwareRef = "mongoAuditor", dateTimeProviderRef = "mongoAuditDateTimeProvider")` + `@EnableConfigurationProperties(MyMongoProperties.class)` + `@EnableTransactionManagement`.
- `mongoDatabaseFactory(MyMongoProperties, Environment, customizers)` — the only multi-tenancy-relevant component; built from `spring.mongodb.uri` (Spring Boot 4) or the legacy `spring.data.mongodb.uri`, otherwise assembled from `spring.data.mongodb.my.*` properties as `scheme://user:password@seedList/database?options`; applies all `MongoClientSettingsBuilderCustomizer`s manually because Spring doesn't when a custom factory is defined.
- `commonsMongoClientSettingsBuilderCustomizer()` — forces `UuidRepresentation.STANDARD` (unconditional bean).
- Auditing: `mongoAuditor()` (a `MongoAuditor`, replaceable by bean name) and `mongoAuditDateTimeProvider()` returning `Instant.now()` (native Mongo auditing lacks `Instant` support).
- `commonsMongoCustomConversions()` — `ZonedDateTime`/`LocalDate` ↔ Mongo `Date` (dates always stored as UTC midnight to avoid 1-day shifts) and `BigDecimal` ↔ `Decimal128`.
- `commonsValidatingMongoEventListener(...)` — `ValidatingEntityCallback` running Bean Validation (`@NotNull` etc.) on documents before save.
- `mongoCascadeSaveListener(MongoTemplate)` — enables `@MongoCascadeSave`.
- `enhancedMongoRepositoryValidator(ApplicationContext)` — `SmartInitializingSingleton` running `EnhancedMongoRepositoryValidator` after all singletons are created.
- `mongoAuditDetailsMapper()` — the MapStruct mapper bean.

## Quick Start

Add the starter and define connection properties (the URI variants win when present, e.g. Testcontainers in tests):

```yaml
spring:
  data:
    mongodb:
      my:
        scheme: mongodb
        seed-list: host1:27017,host2:27017
        database: mydb
        username: myuser
        password: secret
        options: ?replicaSet=rs0
```

That's all — repositories, auditing, validation and cascade saves now work; declare repositories as `EnhancedMongoRepository` extensions.

## Examples

### Property precedence for the connection

```java
// effective order in deriveConnectionString(...):
// 1. spring.mongodb.uri            (Spring Boot 4 name)
// 2. spring.data.mongodb.uri       (legacy Spring Boot 3 name, kept for migrating apps)
// 3. assembled from MyMongoProperties (scheme://username:password@seedList/database?options)
```

### Transactions

Transaction managers and transaction templates are intentionally NOT created automatically (multi-tenancy, JPA/Mongo combinations differ per project) — the app defines them and refers to the standard bean names collected in `MongoConstants`:

```java
@Transactional(MongoConstants.TRANSACTION_MANAGER_BEAN)
public void transferDocuments() {
    // Mongo ACID transaction, needs a MongoTransactionManager bean named 'mongoTransactionManager'
}
```

### Overridable beans

Every database/auditing bean is `@ConditionalOnMissingBean` (or conditioned on the bean name): `mongoDatabaseFactory`, `mongoAuditor`, `mongoAuditDateTimeProvider`, `mongoAuditDetailsMapper`. The converters, validation callback, cascade-save listener, UUID customizer and repository validator are unconditional.

## Notes

- **Auditing dates:** `mongoAuditDateTimeProvider` exists because native Mongo auditing can only initialize `java.util.Date`, Joda types and `long` — this provider supplies `Instant.now()` for `@CreatedDate`/`@LastModifiedDate` fields of type `Instant`. It is distinct from `MongoCustomConversions`, which handles non-audit date properties.
- **LocalDate storage:** written as Mongo `Date` at UTC midnight — reading in a different time zone without the registered converters can shift the date by one day.
- **Boot 4 property rename:** `spring.data.mongodb.uri` → `spring.mongodb.uri`; both are checked.
- **Nested converter classes** (`ZonedDateTimeToMongoDateConverter`, `MongoDateToZonedDateTimeConverter`, `LocalDateToMongoDateConverter`, `MongoDateToLocalDateConverter`, `BigDecimalToDecimal128Converter`, `Decimal128ToBigDecimalConverter`) are public static — reusable if you build your own `MongoCustomConversions`.

## See Also

- [CommonsFlamingockAutoConfiguration](CommonsFlamingockAutoConfiguration.md) — the Flamingock migration half of the starter
- [MyMongoProperties](../domain/MyMongoProperties.md) — the `spring.data.mongodb.my.*` properties consumed here
- [MongoConstants](../domain/MongoConstants.md) — bean names for transaction managers/templates and shared templates
- [MongoAuditor](../audit/MongoAuditor.md) — the default auditor bean
- [MongoCascadeSaveListener](../MongoCascadeSaveListener.md) — the cascade-save bean registered here
- [EnhancedMongoRepositoryValidator](../EnhancedMongoRepositoryValidator.md) — the startup validation registered here
- [Module README](../../../../../../README.md)
