# MyMongoProperties

`guru.nicks.commons.mongo.domain.MyMongoProperties` — module `commons-mongo-starter`.

Custom connection properties (prefix `spring.data.mongodb.my`) which Spring Boot itself doesn't know: `CommonsMongoAutoConfiguration` assembles a connection URI out of them — `scheme://username:password@seedList/database?options` — whenever no explicit `spring.mongodb.uri` / `spring.data.mongodb.uri` is set.

## Overview

- `scheme` (`@NotBlank`) — `mongodb` / `mongodb+srv`.
- `seedList` (`@NotBlank`) — `host1:port1,host2:port2, ...`.
- `database` (`@NotBlank`) — database name.
- `username`, `password` — optional (Mongo may run without auth — for tests only); the password is excluded from `toString()`.
- `options` — optional query string appended to the URI (e.g. `?replicaSet=rs0`).
- Immutable `@Value` class (`@NonFinal` so CGLIB can subclass it for binding) with `@Builder(toBuilder = true)`; validated via `@Validated`.

## Quick Start

```yaml
spring:
  data:
    mongodb:
      my:
        scheme: mongodb+srv
        seed-list: cluster0.abcde.mongodb.net
        database: mydb
        username: myuser
        password: secret
        options: ?retryWrites=true
```

All five optional parts may be omitted (e.g. auth-less local testing):

```yaml
spring:
  data:
    mongodb:
      my:
        scheme: mongodb
        seed-list: localhost:27017
        database: testdb
```

## Examples

### Explicit URI wins

During tests, point the app at Testcontainers with a full URI — `MyMongoProperties` is then not used for connection (its `scheme`/`seedList`/`database` still must be set, being `@NotBlank`, but the URI takes precedence):

```yaml
spring:
  mongodb:
    uri: mongodb://localhost:32768/testdb   # Spring Boot 4 name
  # data:
  #   mongodb:
  #     uri: mongodb://localhost:32768/testdb   # legacy Spring Boot 3 name, still supported
```

### Injecting the properties

The bean is registered by `CommonsMongoAutoConfiguration` via `@EnableConfigurationProperties`; inject it anywhere:

```java
import guru.nicks.commons.mongo.domain.MyMongoProperties;
import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Service
public class DbInfoService {

    private final MyMongoProperties mongoProperties;

    public String describe() {
        return mongoProperties.getScheme() + "://" + mongoProperties.getSeedList()
                + "/" + mongoProperties.getDatabase();
    }

}
```

## Notes

- **No auth is a test-only setup:** technically Mongo may work without `username`/`password`, but don't do that in production.
- **Property binding:** values bind from `spring.data.mongodb.my.*` — not to be confused with Boot's own `spring.data.mongodb.*` keys.
- **Password is not logged:** `@ToString.Exclude` keeps it out of `toString()` output.

## See Also

- [CommonsMongoAutoConfiguration](../config/CommonsMongoAutoConfiguration.md) — consumes these properties to build the database factory
- [MongoConstants](MongoConstants.md) — bean names for transaction managers and shared-database beans
- [Module README](../../../../../../README.md)
