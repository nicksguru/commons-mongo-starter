package guru.nicks.commons.mongo.impl;

import guru.nicks.commons.cloud.domain.CloudFile;
import guru.nicks.commons.exception.http.NotFoundException;
import guru.nicks.commons.service.CloudFileStorageService;
import guru.nicks.commons.utils.ResourceUtils;

import am.ik.yavi.meta.ConstraintArguments;
import com.mongodb.BasicDBObject;
import com.mongodb.client.gridfs.model.GridFSFile;
import jakarta.annotation.Nullable;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.StringUtils;
import org.bson.BsonObjectId;
import org.bson.types.ObjectId;
import org.springframework.core.io.Resource;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsCriteria;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import static guru.nicks.commons.validation.dsl.ValiDsl.checkNotBlank;
import static guru.nicks.commons.validation.dsl.ValiDsl.checkNotNull;
import static org.springframework.data.mongodb.core.aggregation.Fields.UNDERSCORE_ID;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * Mongo GridFS-based implementation.
 */
@RequiredArgsConstructor
public class MongoCloudFileStorageServiceImpl implements CloudFileStorageService {

    /**
     * Computed once: whether the default filesystem exposes POSIX attributes (false on Windows, where JDK temp file
     * defaults are already owner-only).
     */
    private static final boolean POSIX_ATTRIBUTES_SUPPORTED =
            FileSystems.getDefault().supportedFileAttributeViews().contains("posix");

    /**
     * Hard upper bound for a single save: the stream must be read fully in order to calculate its checksum, however no
     * more than {@link Integer#MAX_VALUE} bytes can be read (as per {@link CloudFileStorageService} contract).
     */
    private static final long MAX_UPLOAD_SIZE_BYTES = Integer.MAX_VALUE;

    private static final int IO_BUFFER_SIZE = 8 * 1024;

    @NonNull // Lombok creates runtime nullness check for this own annotation only
    private final GridFsTemplate gridFsTemplate;

    /**
     * Isolated spool directory, created lazily on first upload; atomic because save() may run concurrently.
     */
    private final AtomicReference<Path> spoolDirectory = new AtomicReference<>();

    /**
     * Builds the filename regex for {@link #listFiles(String)}: the caller-supplied prefix is embedded as a quoted
     * literal, so regex metacharacters in it can neither broaden the match nor inject a regex.
     *
     * @param path path prefix
     * @return regex matching the prefix and everything under it
     */
    public static String buildFilenameRegex(String path) {
        return Pattern.quote(ResourceUtils.normalizePathPrefix(path)) + ".*";
    }

    /**
     * @return SHA-256 digest which, unlike {@link MessageDigest#getInstance(String)}, never fails because SHA-256 is
     *         mandated by the JVM specification
     */
    private static MessageDigest getSha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    /**
     * Creates a spool file with owner-only 'rw-------' POSIX permissions applied atomically at creation time.
     * Filesystems without a POSIX view (e.g. Windows) fall back to plain JDK creation, whose defaults are owner-only
     * there.
     *
     * @param directory parent spool directory
     * @return created spool file
     * @throws IOException file creation failure
     */
    private static Path createSpoolFile(Path directory) throws IOException {
        if (!POSIX_ATTRIBUTES_SUPPORTED) {
            return Files.createTempFile(directory, "commons-mongo-upload-", ".tmp");
        }

        return Files.createTempFile(directory, "commons-mongo-upload-", ".tmp",
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
    }

    private static Path createSpoolDirectory() throws IOException {
        if (!POSIX_ATTRIBUTES_SUPPORTED) {
            return Files.createTempDirectory("commons-mongo-spool-");
        }

        return Files.createTempDirectory("commons-mongo-spool-",
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
    }

    /**
     * Removes the temporary file, ignoring failures because it's a best-effort cleanup which must not mask the
     * operation result.
     *
     * @param tempFile file to remove
     */
    private static void deleteQuietly(Path tempFile) {
        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException e) {
            // nothing to do - this is best-effort cleanup
        }
    }

    /**
     * NOTE: stream is read fully, in order to calculate its checksum, however no more than {@link Integer#MAX_VALUE}
     * bytes can be read here.
     *
     * @throws IllegalArgumentException stream size is larger than {@link Integer#MAX_VALUE}
     */
    @ConstraintArguments
    @Override
    public CloudFile save(@Nullable String userId, InputStream inputStream, String filename, MediaType contentType,
            Map<String, ?> metadata) {
        checkNotNull(inputStream, _MongoCloudFileStorageServiceImplSaveArgumentsMeta.INPUTSTREAM.name());
        checkNotBlank(filename, _MongoCloudFileStorageServiceImplSaveArgumentsMeta.FILENAME.name());
        checkNotNull(contentType, _MongoCloudFileStorageServiceImplSaveArgumentsMeta.CONTENTTYPE.name());

        var dbMetadata = new BasicDBObject();

        if (MapUtils.isNotEmpty(metadata)) {
            dbMetadata.putAll(metadata);
        }

        if (StringUtils.isNotBlank(userId)) {
            dbMetadata.put("userId", userId);
        }

        // spool the content to a temporary file while computing its checksum: memory consumption stays constant no
        // matter how large the file is, and the checksum must be known before the upload starts because it travels in
        // metadata
        SpooledContent spooledContent;
        try {
            spooledContent = spoolContent(inputStream);
        } catch (IOException e) {
            throw new IllegalArgumentException("Stream failure: " + e.getMessage(), e);
        }

        ObjectId id;
        try {
            dbMetadata.put("checksum", spooledContent.checksum());

            try (InputStream spooledStream = Files.newInputStream(spooledContent.file())) {
                id = gridFsTemplate.store(spooledStream, filename, contentType.toString(), dbMetadata);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Spooled file failure: " + e.getMessage(), e);
        } finally {
            deleteQuietly(spooledContent.file());
        }

        // delete previous file versions; '_id != stored id' makes this a single atomic delete which can never remove
        // the version just stored, even if another thread saves the same filename concurrently (last deleter wins)
        gridFsTemplate.delete(query(GridFsCriteria.whereFilename().is(filename))
                .addCriteria(Criteria.where(UNDERSCORE_ID).ne(id)));

        return getById(id.toString());
    }

    @Override
    public Optional<CloudFile> findByFilename(String filename) {
        GridFsResource resource = gridFsTemplate.getResource(filename);

        return Optional.of(resource)
                .filter(Resource::exists)
                .map(this::retrieveResourceInfo);
    }

    @Override
    public Optional<CloudFile> findById(String id) {
        GridFSFile file = gridFsTemplate.findOne(new Query(
                Criteria.where(UNDERSCORE_ID).is(id)));

        return Optional.ofNullable(file)
                .map(gridFsTemplate::getResource)
                .filter(Resource::exists)
                .map(this::retrieveResourceInfo);
    }

    @Override
    public InputStream getInputStream(String id) {
        GridFSFile file = gridFsTemplate.findOne(new Query(
                Criteria.where(UNDERSCORE_ID).is(id)));

        return Optional.ofNullable(file)
                .map(gridFsTemplate::getResource)
                .filter(Resource::exists)
                .map(resource -> {
                    try {
                        return resource.getInputStream();
                    } catch (IOException e) {
                        throw new NotFoundException(e.getMessage(), e);
                    }
                })
                .orElseThrow(NotFoundException::new);
    }

    /**
     * Lists the files whose names start with the given path prefix. The prefix is treated as a literal (regex
     * metacharacters in it, such as {@code .}, never broaden the match).
     */
    @Override
    public List<CloudFile> listFiles(String path) {
        var query = new Query(GridFsCriteria.whereFilename().regex(buildFilenameRegex(path)));
        var files = new ArrayList<CloudFile>();

        gridFsTemplate.find(query)
                .map(gridFsTemplate::getResource)
                .map(this::retrieveResourceInfo)
                .into(files);
        return files;
    }

    @Override
    public void deleteById(String id) {
        gridFsTemplate.delete(new Query(
                Criteria.where(UNDERSCORE_ID).is(id)));
    }

    /**
     * Copies the stream into a temporary file computing its SHA-256 checksum on the fly, so that files of arbitrary
     * size (up to {@link #MAX_UPLOAD_SIZE_BYTES}) can be saved without buffering them in memory.
     * <p>
     * The file is created inside an isolated owner-only spool directory with 'rw-------' permissions applied atomically
     * at creation time (mirroring the S3 implementation), so spooled content is never observable by other users.
     *
     * @param inputStream content to spool
     * @return spooled content with its checksum
     * @throws IOException              stream failure
     * @throws IllegalArgumentException stream is larger than {@link #MAX_UPLOAD_SIZE_BYTES}
     */
    private SpooledContent spoolContent(InputStream inputStream) throws IOException {
        Path tempFile = createSpoolFile(getSpoolDirectory());
        MessageDigest digest = getSha256Digest();

        try (var outputStream = Files.newOutputStream(tempFile);
                var digestInputStream = new DigestInputStream(inputStream, digest)) {
            byte[] buffer = new byte[IO_BUFFER_SIZE];
            long totalBytes = 0;
            int length;

            // read the stream fully, enforcing the documented size cap
            while ((length = digestInputStream.read(buffer)) > 0) {
                totalBytes += length;

                if (totalBytes > MAX_UPLOAD_SIZE_BYTES) {
                    throw new IllegalArgumentException("Stream is larger than " + MAX_UPLOAD_SIZE_BYTES + " bytes");
                }

                outputStream.write(buffer, 0, length);
            }
        } catch (IOException | RuntimeException e) {
            // the partially written file is useless - remove it without masking the original failure
            try {
                Files.deleteIfExists(tempFile);
            } catch (IOException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }

            throw e;
        }

        return new SpooledContent(tempFile, HexFormat.of().formatHex(digest.digest()));
    }

    /**
     * Creates the isolated spool directory with owner-only 'rwx------' permissions, applying the same non-POSIX
     * fallback as {@link #createSpoolFile(Path)}.
     *
     * @return created spool directory
     * @throws IOException directory creation failure
     */
    private Path getSpoolDirectory() throws IOException {
        // fast path: the directory is already published
        Path dir = spoolDirectory.get();
        if (dir != null) {
            return dir;
        }

        Path created = createSpoolDirectory();

        // lock-free publish: exactly one CAS(null -> created) wins, so exactly one directory is published and
        // registered for exit-cleanup; each loser's own directory is still empty and gets deleted immediately
        // below, so no duplicate directories are leaked and no locks are needed
        if (spoolDirectory.compareAndSet(null, created)) {
            // cached directory is intentionally not deleted per call; each spool file removes itself in
            // save()'s finally block, so the directory is empty at JVM exit and deleteOnExit (or container
            // teardown) collects it
            created.toFile().deleteOnExit();
            return created;
        }

        // CAS loser: another thread won the race, so best-effort remove the just-created empty duplicate
        try {
            Files.delete(created);
        } catch (IOException e) {
            // nothing to do - the duplicate directory stays on disk until JVM exit
        }

        // non-null because the CAS failed only after another thread published a directory
        return spoolDirectory.get();
    }

    @SneakyThrows
    private CloudFile retrieveResourceInfo(GridFsResource resource) {
        return CloudFile.builder()
                .id(((BsonObjectId) resource.getId()).getValue().toHexString())
                .filename(resource.getFilename())
                .userId(findUserIdInMetadata(resource).orElse(null))
                .checksum(findChecksumInMetadata(resource).orElse(null))
                .contentType(MediaType.valueOf(resource.getContentType()))
                .size(resource.contentLength())
                .lastModified(Instant.ofEpochMilli(resource.lastModified()))
                .build();
    }

    private Optional<String> findUserIdInMetadata(GridFsResource resource) {
        // metadata, at least empty, always exists
        return Optional.ofNullable(resource.getOptions().getMetadata().get("userId"))
                .map(Object::toString);
    }

    private Optional<String> findChecksumInMetadata(GridFsResource resource) {
        // metadata, at least empty, always exists
        return Optional.ofNullable(resource.getOptions().getMetadata().get("checksum"))
                .map(Object::toString);
    }

    /**
     * Content spooled to a temporary file, with its SHA-256 checksum.
     */
    private record SpooledContent(

            Path file,
            String checksum) {
    }

}
