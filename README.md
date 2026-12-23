# [Nicks.Guru](https://nicks.guru) Commons Mongo Starter

![Latest version](https://img.shields.io/maven-central/v/guru.nicks.commons/mongo-starter?filter=!25.*&label=Latest%20version:&cacheSeconds=10800)
:rocket:
![Release date](https://img.shields.io/maven-central/last-update/guru.nicks.commons/mongo-starter?label=&color=orange&cacheSeconds=10800)

Starter for working with MongoDB.

## Versioning

The version format is inspired by [Scalver](https://scalver.org) and looks like `M.yymmdd.N` (in UTC timezone), where:

* `M`  - major version, same as in [SemVer](https://semver.org): starts from 0, increments in case of backwards
  incompatibility
* `yy` - year minus 2000: 25 for 2025, 100 for 2100
* `mm` - month (zero-padded): 01 = Jan, 02 = Feb, 12 = Dec
* `dd` - day of month (zero-padded): 01 to 31
* `N`  - incremental build number, starts from 0 every day

## Usage

See full version history on
[Maven Central](https://central.sonatype.com/namespace/guru.nicks.commons), use as follows:

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>guru.nicks.commons</groupId>
            <artifactId>bom</artifactId>
            <!-- 400.* for Sprint Boot 4; 100.* for Spring Boot 3 -->
            <version>400.261223.0</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
<dependency>
    <groupId>guru.nicks.commons</groupId>
    <artifactId>mongo-starter</artifactId>
</dependency>
</dependencies>
```

## Documentation

To browse the API documentation, click [here](https://nicks.guru/commons/commons-mongo-starter/apidocs).

### Usage Examples

Copy-paste-ready boilerplate for the classes of this module, one page per class (docs mirror the package structure).

#### `guru.nicks.commons.mongo` — cascade save, FTS listener & utilities

| Class                                                                                                                       | Purpose                                                                                                                      |
|-----------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------|
| [AbstractFullTextSearchAwareDocumentListener](docs/guru/nicks/commons/mongo/AbstractFullTextSearchAwareDocumentListener.md) | Rebuilds full-text-search ngram fields of documents on every Spring Data save (prefix = high priority, infix = low priority) |
| [EnhancedMongoRepositoryValidator](docs/guru/nicks/commons/mongo/EnhancedMongoRepositoryValidator.md)                       | Fail-fast startup validation of enhanced repositories: materialized generics + argumentless exception constructors           |
| [MongoArrayAppender](docs/guru/nicks/commons/mongo/MongoArrayAppender.md)                                                   | Atomic array append in a single aggregation-pipeline update; missing/non-array fields treated as empty; optional last-N cap  |
| [MongoCascadeSave](docs/guru/nicks/commons/mongo/MongoCascadeSave.md)                                                       | Field annotation marking `@DBRef`/`@DocumentReference` references for transparent cascade insert/update on parent save       |
| [MongoCascadeSaveCallback](docs/guru/nicks/commons/mongo/MongoCascadeSaveCallback.md)                                       | Reflection callback persisting cascade children (bulk replace-upsert per document class)                                     |
| [MongoCascadeSaveListener](docs/guru/nicks/commons/mongo/MongoCascadeSaveListener.md)                                       | Mongo event listener running cascade save before every document save                                                         |

#### `guru.nicks.commons.mongo.audit` — document auditing

| Class                                                                               | Purpose                                                                                                               |
|-------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------|
| [AuditableDocument](docs/guru/nicks/commons/mongo/audit/AuditableDocument.md)       | Base document: `@Id` + created/modified date and by, `Persistable` semantics, no `@Version` (cascade-save compatible) |
| [AuditDetailsDocument](docs/guru/nicks/commons/mongo/audit/AuditDetailsDocument.md) | Auditor snapshot embedded in audit fields: user ID + trace ID                                                         |
| [MongoAuditor](docs/guru/nicks/commons/mongo/audit/MongoAuditor.md)                 | `AuditorAware` resolving the current Spring Security `UserDetails` principal                                          |

#### `guru.nicks.commons.mongo.config` — auto-configuration

| Class                                                                                                            | Purpose                                                                                                                                       |
|------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------|
| [CommonsFlamingockAutoConfiguration](docs/guru/nicks/commons/mongo/config/CommonsFlamingockAutoConfiguration.md) | Flamingock target system + audit store running Mongo DB migrations on the primary `MongoTemplate`                                             |
| [CommonsMongoAutoConfiguration](docs/guru/nicks/commons/mongo/config/CommonsMongoAutoConfiguration.md)           | Starter wiring: DB factory from properties, auditing, UUID/date/decimal conversions, validation, cascade saves, repository startup validation |

#### `guru.nicks.commons.mongo.domain` — documents & constants

| Class                                                                                              | Purpose                                                                                                |
|----------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------|
| [FullTextSearchAwareDocument](docs/guru/nicks/commons/mongo/domain/FullTextSearchAwareDocument.md) | Base document for ngram fuzzy search: listener-maintained ngram fields + `@Language` document language |
| [MongoConstants](docs/guru/nicks/commons/mongo/domain/MongoConstants.md)                           | Bean names (transactions, shared template), case/diacritics-ignoring collation, FTS language tuning    |
| [MongoSearchLanguage](docs/guru/nicks/commons/mongo/domain/MongoSearchLanguage.md)                 | Mongo full-text search languages + `Accept-Language` header parsing                                    |
| [MyMongoProperties](docs/guru/nicks/commons/mongo/domain/MyMongoProperties.md)                     | `spring.data.mongodb.my.*` connection properties assembled into the Mongo URI                          |
| [SequenceDocument](docs/guru/nicks/commons/mongo/domain/SequenceDocument.md)                       | Named counter documents in the `sequences` collection (ID = sequence name)                             |

#### `guru.nicks.commons.mongo.impl` — implementations

| Class                                                                                                      | Purpose                                                                              |
|------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------|
| [MongoCloudFileStorageServiceImpl](docs/guru/nicks/commons/mongo/impl/MongoCloudFileStorageServiceImpl.md) | GridFS file storage: save with checksum + version replacement, find/read/list/delete |
| [MongoSequenceServiceImpl](docs/guru/nicks/commons/mongo/impl/MongoSequenceServiceImpl.md)                 | Atomic sequence generator: `findAndModify` + `$inc` + upsert on `SequenceDocument`   |

#### `guru.nicks.commons.mongo.mapper` — MapStruct helpers

| Class                                                                                                      | Purpose                                                                                     |
|------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------|
| [IgnoreMongoAuditFields](docs/guru/nicks/commons/mongo/mapper/IgnoreMongoAuditFields.md)                   | Meta-annotation ignoring the four audit fields when mapping into documents                  |
| [IgnoreMongoFullTextSearchFields](docs/guru/nicks/commons/mongo/mapper/IgnoreMongoFullTextSearchFields.md) | Meta-annotation ignoring FTS ngram fields and `documentLanguage`                            |
| [MongoAuditDetailsMapper](docs/guru/nicks/commons/mongo/mapper/MongoAuditDetailsMapper.md)                 | Maps a document's audit details to `AuditDetailsDto` (who created/modified, with trace IDs) |
| [MongoGeoMapper](docs/guru/nicks/commons/mongo/mapper/MongoGeoMapper.md)                                   | `Point`/`GeoJsonPoint` ↔ `GeoPointDto` (lat/lon) conversions                                |

#### `guru.nicks.commons.mongo.repository` — repositories

| Class                                                                                          | Purpose                                                                                                                                           |
|------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------|
| [EnhancedMongoRepository](docs/guru/nicks/commons/mongo/repository/EnhancedMongoRepository.md) | All-in-one repository interface: throwing `getById`, full-text search, filter+collation search, cursor streams, partial updates, insert-if-absent |

#### `guru.nicks.commons.mongo.service` — services

| Class                                                                                 | Purpose                              |
|---------------------------------------------------------------------------------------|--------------------------------------|
| [MongoSequenceService](docs/guru/nicks/commons/mongo/service/MongoSequenceService.md) | Named `long` sequences starting at 1 |

## AI Tip

Grab a 10% discount on **GLM Coding Plan**.

🚀 Full support for 10+ top coding tools such as Claude Code, Cursor, Cline, Kilo Code, Roo Code.
**[Subscribe now](https://z.ai/subscribe?ic=FQFBJRY7RM)** and take advantage of the limited-time offer.

![score](assets/glm47-score.png)

## Disclaimer

THIS CODE IS PROVIDED "AS IS" WITHOUT WARRANTY OF ANY KIND, EITHER EXPRESSED OR IMPLIED, INCLUDING BUT NOT LIMITED
TO THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE. USE AT YOUR OWN RISK.

Copyright © 2025-2027 [nicks.guru](https://nicks.guru). All rights reserved.
