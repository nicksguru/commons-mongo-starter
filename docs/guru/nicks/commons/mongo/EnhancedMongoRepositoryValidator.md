# EnhancedMongoRepositoryValidator

`guru.nicks.commons.mongo.EnhancedMongoRepositoryValidator` — module `commons-mongo-starter`.

Fail-fast startup validation for `EnhancedMongoRepository` beans: unmaterialized generics and a missing argumentless constructor in the exception class — problems which previously surfaced only at the first `getById` miss — are verified eagerly during context refresh. Pure reflection on repository interfaces, no database access.

## Overview

- `validate(ApplicationContext)` checks every `org.springframework.data.repository.Repository` bean found in the context; non-enhanced repositories are ignored (no-op when none are enhanced).
- `validate(Collection<?>)` validates a given set of beans (possibly proxies) — proxy-safe because repository proxies implement the user's repository interface.
- Exercises the same reflection the runtime path uses: resolving document/exception classes fails on unmaterialized generics; then the exception class must expose an argumentless constructor.
- `convertToSearchPredicate(F)` needs no check — it's abstract and enforced by Spring Data query derivation at startup.
- Failures throw `IllegalStateException` naming the user-facing repository interface (not a generated proxy class).
- Invoked automatically at startup via the `enhancedMongoRepositoryValidator` `SmartInitializingSingleton` bean in `CommonsMongoAutoConfiguration`.

## Quick Start

Nothing to do when the starter's auto-configuration is active — validation runs once all singletons are instantiated. To run it manually (e.g. in tests):

```java
import guru.nicks.commons.mongo.EnhancedMongoRepositoryValidator;
import org.springframework.context.ApplicationContext;

EnhancedMongoRepositoryValidator.validate(applicationContext);
// IllegalStateException on the first broken repository found
```

## Examples

### What fails and when

A repository whose `EnhancedMongoRepository` generics are not materialized directly (e.g. an intermediate subinterface without concrete types) fails with `Failed to resolve document/exception class in repository [<interface name>]`. An exception class without an argumentless constructor fails with `Can't find argumentless constructor for exception class [<class name>]`.

```java
// breaks startup (E has no argumentless constructor):
public class UserNotFoundException extends RuntimeException {
    public UserNotFoundException(String message) { // no argumentless constructor
        super(message);
    }
}

public interface UserRepository extends
        EnhancedMongoRepository<UserDocument, ObjectId, UserNotFoundException, Void> {
}
// IllegalStateException at context refresh, before MongoDB is even contacted
```

### Validating an explicit bean collection

```java
import java.util.Collection;

Collection<?> repositoryBeans = ...; // e.g. beans of interest from a context
EnhancedMongoRepositoryValidator.validate(repositoryBeans);
```

Plain Spring Data repositories in the collection are skipped silently — only beans implementing `EnhancedMongoRepository` are examined.

## Notes

- **Error messages name the user's interface:** `findRepositoryInterface(...)` walks the (possibly proxy) bean class's interfaces to find the one extending `EnhancedMongoRepository`, falling back to the class itself.
- **Validation is shallow:** it verifies generics materialization and the exception constructor only — index existence, collations and collection setup are the app's (migrations') responsibility.
- **Timing:** as a `SmartInitializingSingleton` it runs after all singletons are instantiated, during context refresh — not on first repository use.

## See Also

- [EnhancedMongoRepository](repository/EnhancedMongoRepository.md) — the interface being validated
- [CommonsMongoAutoConfiguration](config/CommonsMongoAutoConfiguration.md) — registers the `enhancedMongoRepositoryValidator` bean
- [Module README](../../../../../README.md)
- Cucumber tests: [EnhancedMongoRepositoryValidator.feature](../../../../../src/test/resources/cucumber/EnhancedMongoRepositoryValidator.feature)
