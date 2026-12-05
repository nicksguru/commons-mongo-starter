# MongoSequenceService

`guru.nicks.commons.mongo.service.MongoSequenceService` — module `commons-mongo-starter`.

Interface for generating values of named sequences stored in MongoDB: a classic counter-per-name service for human-readable order numbers etc. Depend on this interface in app code; `MongoSequenceServiceImpl` is the Mongo implementation to register as a bean.

## Overview

- Single method: `long generateNextValue(String sequenceName)` — returns the next value for the given sequence, starting with 1.
- `sequenceName` doubles as the primary key of the underlying `SequenceDocument` (collection `sequences`).
- Implementations must be atomic across concurrent callers — each call yields a distinct value.
- Values are plain `long`s: no gaps-free guarantee (a rolled-back transaction may leave a gap), no upper-bound management.

## Quick Start

```java
import guru.nicks.commons.mongo.impl.MongoSequenceServiceImpl;
import guru.nicks.commons.mongo.service.MongoSequenceService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;

@Configuration
public class SequenceConfig {

    @Bean
    public MongoSequenceService mongoSequenceService(MongoTemplate mongoTemplate) {
        return new MongoSequenceServiceImpl(mongoTemplate);
    }

}
```

```java
@RequiredArgsConstructor
@Service
public class OrderNumberService {

    private final MongoSequenceService mongoSequenceService;

    public String nextOrderNumber() {
        return "ORD-%08d".formatted(mongoSequenceService.generateNextValue("order-number"));
    }

}
```

## Examples

### Several independent sequences

Each sequence name is its own counter; new names start at 1 implicitly:

```java
long nextInvoice = mongoSequenceService.generateNextValue("invoice");
long nextOrder = mongoSequenceService.generateNextValue("order");     // independent of 'invoice'
long nextInvoiceAgain = mongoSequenceService.generateNextValue("invoice"); // nextInvoice + 1
```

### Formatting with padding

```java
String documentNo = "%s-%06d".formatted(year, mongoSequenceService.generateNextValue(year + "-docs"));
// e.g. "2026-000042"
```

## Notes

- **No pre-registration:** the first call for a new name creates the sequence document via upsert.
- **Gap tolerance:** sequence values are for ordering/numbering, not for strict accounting — concurrent transactions may produce gaps in reserved ranges.
- **Interface-first:** code against `MongoSequenceService` so the storage backend can be swapped (the impl page shows how the bean is defined).

## See Also

- [MongoSequenceServiceImpl](../impl/MongoSequenceServiceImpl.md) — the atomic `findAndModify` implementation and its bean wiring
- [SequenceDocument](../domain/SequenceDocument.md) — the stored counter document (`sequences` collection)
- [Module README](../../../../../../README.md)
