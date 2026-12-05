# MongoCloudFileStorageServiceImpl

`guru.nicks.commons.mongo.impl.MongoCloudFileStorageServiceImpl` — module `commons-mongo-starter`.

Mongo GridFS-backed implementation of the `CloudFileStorageService` interface (declared in the `utils` module): saves files with an owner ID and SHA-256 checksum, replaces previous versions of the same filename, and reads/lists/deletes stored files. Define it as a bean in your app when GridFS should be the file storage.

## Overview

- Constructor takes the `GridFsTemplate` (`@RequiredArgsConstructor`) — not registered by the auto-configuration; wire it yourself.
- `save(userId, inputStream, filename, contentType, metadata)` — reads the stream fully (max `Integer.MAX_VALUE` bytes), computes the checksum (`computeChecksum(...)` → SHA-256 hex by default), stores `userId` in GridFS metadata, deletes previous versions of the same filename and returns the new `CloudFile`.
- `findByFilename(String)` / `findById(String)` — metadata lookups (no content fetch), `Optional`-returning.
- `getInputStream(String)` — file content; `NotFoundException` when missing or unreadable.
- `listFiles(String path)` — regex `prefix*` search over GridFS filenames (subdirectories not traversed).
- `deleteById(String id)` — no-op when the ID is unknown.

## Quick Start

```java
import guru.nicks.commons.mongo.impl.MongoCloudFileStorageServiceImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;

@Configuration
public class FileStorageConfig {

    @Bean
    public MongoCloudFileStorageServiceImpl cloudFileStorageService(GridFsTemplate gridFsTemplate) {
        return new MongoCloudFileStorageServiceImpl(gridFsTemplate);
    }

}
```

```java
import org.springframework.http.MediaType;

CloudFile file = cloudFileStorageService.save(
        userId, inputStream, "avatars/u123.png", MediaType.IMAGE_PNG);
String checksum = file.getChecksum(); // SHA-256 hex
```

## Examples

### Save replaces same-name versions

`save(...)` first collects IDs of existing files with the same filename, stores the new content, then deletes the old versions. The user ID goes into GridFS metadata key `"userId"` (the `CloudFileStorageService.METADATA_USER_ID` constant), the checksum into `"checksum"`.

```java
try (InputStream in = new ByteArrayInputStream(pngBytes)) {
    CloudFile file = cloudFileStorageService.save(
            userId, in, "avatars/u123.png", MediaType.IMAGE_PNG, Map.of("scope", "profile"));
}
```

### Read back and download

```java
CloudFile meta = cloudFileStorageService.findByFilename("avatars/u123.png")
        .orElseThrow(() -> new NotFoundException("Avatar not found"));

try (InputStream content = cloudFileStorageService.getInputStream(meta.getId())) {
    // stream the stored bytes
}
```

### List and delete

`listFiles("avatars/")` matches everything whose filename starts with the normalized prefix; `deleteById` removes a specific version (IDs are per-version, since `save` may keep history only until replaced).

```java
List<CloudFile> avatars = cloudFileStorageService.listFiles("avatars/");
avatars.forEach(file -> cloudFileStorageService.deleteById(file.getId()));
```

## Notes

- **Stream must be read fully:** the whole content is loaded into memory (`IOUtils.toByteArray`) to compute the checksum — streams larger than `Integer.MAX_VALUE` bytes fail with `IllegalArgumentException`.
- **Checksum override:** `computeChecksum(byte[])` is inherited from `CloudFileStorageService` (SHA-256 hex by default); subclass to change it.
- **IDs are `ObjectId` hex strings:** stored and looked up as strings (`ObjectId.toString()`); `getById(id.toString())` is the final step of `save`.
- **Metadata is optional:** an empty map is fine; `userId` is only stored when not blank.
- **Not multi-tenant aware:** it uses whatever `GridFsTemplate` bean it is given.

## See Also

- [CommonsMongoAutoConfiguration](../config/CommonsMongoAutoConfiguration.md) — provides the `MongoTemplate`/`MongoDatabaseFactory` behind the `GridFsTemplate`
- [Module README](../../../../../../README.md)
