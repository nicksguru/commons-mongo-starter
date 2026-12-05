# MongoCascadeSaveListener

`guru.nicks.commons.mongo.MongoCascadeSaveListener` — module `commons-mongo-starter`.

Mongo event listener which performs transparent cascade save of the properties annotated with `@MongoCascadeSave` before every document save. Registered automatically by `CommonsMongoAutoConfiguration`; you only annotate fields in your documents.

## Overview

- Extends `AbstractMongoEventListener<Object>`, reacting to `BeforeConvertEvent` — i.e. it runs before conversion on every save of every document.
- Walks all fields of the document being saved with a fresh `MongoCascadeSaveCallback`, passing in the document itself and the `MongoTemplate` (constructor-injected).
- Cascade semantics: insert/update of referenced objects only — never removal.
- Works only when documents are saved via Spring Data; it's based on Mongo Spring events.

## Quick Start

Nothing to wire — the auto-configuration registers the bean (`mongoCascadeSaveListener`) built around the context's `MongoTemplate`. Just annotate references:

```java
import guru.nicks.commons.mongo.MongoCascadeSave;
import guru.nicks.commons.mongo.audit.AuditableDocument;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.mapping.DBRef;
import org.springframework.data.mongodb.core.mapping.Document;

@Document
public class OrderDocument extends AuditableDocument<ObjectId> {

    @DBRef
    @MongoCascadeSave
    private List<OrderItemDocument> items;

}
```

```java
orderRepository.save(order); // items are saved first, then the order
```

## Examples

### Custom registration (without the starter's auto-configuration)

If you disable `CommonsMongoAutoConfiguration` or need a differently-configured listener, register a bean yourself — the constructor takes the `MongoTemplate`:

```java
import guru.nicks.commons.mongo.MongoCascadeSaveListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;

@Configuration
public class CustomMongoConfig {

    @Bean
    public MongoCascadeSaveListener mongoCascadeSaveListener(MongoTemplate mongoTemplate) {
        return new MongoCascadeSaveListener(mongoTemplate);
    }

}
```

### What happens on save

For every document save, the listener reflects over the document class fields; a field qualifies for cascade save only when it carries both a reference annotation (`@DBRef` or `@DocumentReference`) and `@MongoCascadeSave`. `null` field values are skipped; `Iterable` values cascade the whole collection. See [MongoCascadeSaveCallback](MongoCascadeSaveCallback.md) for the bulk save strategy per document class.

## Notes

- **Runs on every save of every document** — the callback iterates fields even when none are annotated with `@MongoCascadeSave` (they are skipped quickly).
- **Event-based:** only Spring Data writes trigger it; raw driver writes are not intercepted.
- **A new callback instance is created per save event**, but the class-level `@Id` field lookup cache inside the callback is static, so the reflection cost per class is paid once.

## See Also

- [MongoCascadeSave](MongoCascadeSave.md) — the annotation driving this listener, with all gotchas
- [MongoCascadeSaveCallback](MongoCascadeSaveCallback.md) — the field-walking callback created per save event
- [CommonsMongoAutoConfiguration](config/CommonsMongoAutoConfiguration.md) — registers the `mongoCascadeSaveListener` bean
- [Module README](../../../../../README.md)
