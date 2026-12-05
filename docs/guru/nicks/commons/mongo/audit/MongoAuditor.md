# MongoAuditor

`guru.nicks.commons.mongo.audit.MongoAuditor` — module `commons-mongo-starter`.

`AuditorAware<AuditDetailsDocument>` implementation which resolves the current auditor from Spring Security: the authenticated principal, if it is a `UserDetails`. Registered as the `mongoAuditor` bean by `CommonsMongoAutoConfiguration` and wired into `@EnableMongoAuditing`, so `AuditableDocument` audit fields fill themselves on save.

## Overview

- `getCurrentAuditor()` reads `SecurityContextHolder.getContext().getAuthentication()`, takes its principal, keeps it only when it's a `UserDetails` instance, and wraps it into `AuditDetailsDocument`.
- Returns an empty `Optional` when there is no authentication or the principal is not `UserDetails` (e.g. a `String` or anonymous token) — audit fields then remain unset.
- Never throws; annotated `@Nonnull` (the `Optional` itself is always present as a value).

## Quick Start

Nothing to wire with the starter active — `CommonsMongoAutoConfiguration` registers:

```java
@ConditionalOnMissingBean(name = "mongoAuditor")
@Bean("mongoAuditor")
public AuditorAware<AuditDetailsDocument> mongoAuditor() {
    return new MongoAuditor();
}
```

and `@EnableMongoAuditing(auditorAwareRef = "mongoAuditor", dateTimeProviderRef = "mongoAuditDateTimeProvider")` connects it to auditing.

## Examples

### Supplying your own auditor

Define a bean named `mongoAuditor` to override the default (e.g. to support principals that are not `UserDetails`):

```java
import guru.nicks.commons.mongo.audit.AuditDetailsDocument;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;

import java.util.Optional;

@Configuration
public class CustomAuditorConfig {

    @Bean("mongoAuditor")
    public AuditorAware<AuditDetailsDocument> mongoAuditor() {
        return () -> {
            UserDetails user = ...; // your custom resolution
            return Optional.of(new AuditDetailsDocument(user));
        };
    }

}
```

### When the auditor is empty

With no authenticated `UserDetails` (system jobs, anonymous requests), `getCurrentAuditor()` yields `Optional.empty()`; `AuditableDocument#getCreatedBy()`/`getLastModifiedBy()` then stay `null` while dates are still assigned by `mongoAuditDateTimeProvider`.

## Notes

- **`UserDetails` subclasses only:** the principal is filtered with `UserDetails.class::isInstance` — plain usernames or custom principal types are rejected, not converted.
- **Trace context:** the resulting `AuditDetailsDocument` gets its `traceId` from `LogContext.TRACE_ID` at construction time, i.e. at save time, not at query time.
- **Override by bean name:** the auto-configured bean is `@ConditionalOnMissingBean(name = "mongoAuditor")` — same-name replacement is the intended extension point.

## See Also

- [AuditDetailsDocument](AuditDetailsDocument.md) — the snapshot built from the principal
- [AuditableDocument](AuditableDocument.md) — document base whose audit fields this class feeds
- [CommonsMongoAutoConfiguration](../config/CommonsMongoAutoConfiguration.md) — registers the `mongoAuditor` bean and enables auditing
- [Module README](../../../../../../README.md)
