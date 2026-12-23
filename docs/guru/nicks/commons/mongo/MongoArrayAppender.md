# MongoArrayAppender

`guru.nicks.commons.mongo.MongoArrayAppender` — module `commons-mongo-starter`.

Static utility appending a value to an array field of a Mongo document with a single atomic aggregation-pipeline update (MongoDB 4.2+). Missing, `null`, and non-array fields are treated as empty arrays, unlike `Update.push(...)`, which requires the field to be pre-initialized.

## Overview

- One `updateOne` call with a single pipeline stage: the new value is `$concatArrays` of the existing array (or `[]` for missing/`null`/non-array fields) and the appended value, optionally wrapped in a negative `$slice` to keep the most recent N elements.
- Works at the driver level and bypasses the Spring Data entity lifecycle: audit data must be assigned manually (see [`EnhancedMongoRepository.assignAuditData`](repository/EnhancedMongoRepository.md)), and no lifecycle events fire (so FTS ngram rebuild and cascade saves don't run for this write).
- ID and value are mapped by `mongoTemplate.getConverter()` (as Spring Data would): `String`/`ObjectId` IDs stay as-is, POJO values become embedded documents, enums are stored by name, and dates/UUID/`BigDecimal` follow the starter's conversions.
- `maxArraySize > 0` caps the array to its last N elements, protecting against unbounded growth toward the 16 MB document limit; `0` or a negative value lets the array grow unbounded. The parameter is non-null per the `@NullMarked` contract.
- Returns `UpdateResult`: zero `getModifiedCount()` means the document was not found (no exception is thrown).

## Quick Start

```java
import guru.nicks.commons.mongo.MongoArrayAppender;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class NotificationService {

    private final MongoTemplate mongoTemplate;

    public void recordDelivery(ObjectId notificationId, String channel) {
        var result = MongoArrayAppender.append(
                mongoTemplate,
                "notification",      // collection name, passed literally
                notificationId,      // document ID, mapped by the converter
                "deliveryLog",       // array field name
                channel,             // value to append
                100);                // keep the 100 most recent entries

        if (result.getModifiedCount() == 0) {
            throw new NotFoundException("Notification not found: " + notificationId);
        }
    }

}
```

Resulting update (single atomic operation):

```javascript
{ $set: { deliveryLog: { $slice: [ { $concatArrays: [ { $cond: [ { $isArray: "$deliveryLog" }, "$deliveryLog", [] ] }, [ "email" ] ] }, -100 ] } } }
```

## Examples

### Unbounded array of roles

```java
// roles may grow indefinitely, e.g. a rarely-changing reference list
MongoArrayAppender.append(mongoTemplate, "user", userId, "roles", "ADMIN", 0);
```

### POJO values become embedded documents

```java
// enum is stored by name, POJO is converted by the Mongo converter (no _class discriminator
// is written - on read, mapping follows the entity's declared field type)
record LoginAttempt(Instant at, String ip) {
}

MongoArrayAppender.append(mongoTemplate, "user", userId, "loginHistory",
        new LoginAttempt(Instant.now(), "203.0.113.7"), 10);
```

### Null values and missing fields

```java
// appends a single null element - useful for placeholders
MongoArrayAppender.append(mongoTemplate, "user", userId, "scores", null, 0);

// the "tags" field is missing, null, or a non-array (e.g. a string) - it becomes ["new"] anyway
MongoArrayAppender.append(mongoTemplate, "product", productId, "tags", "new", 0);
```

## Notes

- **MongoDB 4.2+ is required:** the update is an aggregation-pipeline stage (`$set` with `$concatArrays`/`$slice`), not a plain `$push`-style update document.
- **The atomicity scope is one document:** concurrent appends for the same document are serialized by MongoDB, so no value is lost - but two appends to different documents are independent operations.
- **No entity lifecycle:** the write goes through the raw driver, so `AuditableDocument` audit fields are not touched (assign them with [`EnhancedMongoRepository.assignAuditData`](repository/EnhancedMongoRepository.md) before saving) and listeners (FTS rebuild, cascade save) don't observe this change.
- **`maxArraySize` is non-null:** the class is in a `@NullMarked` package, passing `null` throws `NullPointerException`; use `0` (or a negative value) for unbounded growth.
- **The cap keeps the tail:** the negative `$slice` is applied after `$concatArrays`, so the newest elements survive - older ones are discarded.
- **Collection name is literal:** it is not resolved from an entity class via `@Document`; use `mongoTemplate.getCollectionName(MyDocument.class)` if you need that.

## See Also

- [EnhancedMongoRepository](repository/EnhancedMongoRepository.md) — repository interface providing `assignAuditData` for the manual audit assignment this utility requires
- [AuditableDocument](audit/AuditableDocument.md) — document base with the audit fields that are not set automatically here
- [Module README](../../../../../README.md)
