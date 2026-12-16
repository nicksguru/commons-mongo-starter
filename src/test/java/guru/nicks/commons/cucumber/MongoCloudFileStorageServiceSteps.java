package guru.nicks.commons.cucumber;

import guru.nicks.commons.cloud.domain.CloudFile;
import guru.nicks.commons.cucumber.world.TextWorld;
import guru.nicks.commons.mongo.impl.MongoCloudFileStorageServiceImpl;

import com.mongodb.BasicDBObject;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.mockito.Mockito;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.http.MediaType;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Step definitions for testing {@link MongoCloudFileStorageServiceImpl} listing and storing behavior (no mocks needed -
 * GridFsTemplate is faked, Mockito matcher-based stubbing turned out to be unreliable for
 * {@code GridFsTemplate.store(...)} on recent JDKs).
 */
@RequiredArgsConstructor
public class MongoCloudFileStorageServiceSteps {

    // DI
    private final TextWorld textWorld;

    private RecordingGridFsTemplate fakeTemplate;
    private TestableServiceImpl service;
    private CloudFile savedFile;

    @Given("a Mongo file storage service with a recording GridFsTemplate")
    public void givenFileStorageServiceWithRecordingTemplate() {
        fakeTemplate = new RecordingGridFsTemplate();
        service = new TestableServiceImpl(fakeTemplate);
    }

    @When("the filename regex is built for path {string}")
    public void whenFilenameRegexIsBuilt(String path) {
        var throwable = catchThrowable(() ->
                textWorld.setOutput(MongoCloudFileStorageServiceImpl.buildFilenameRegex(path)));
        textWorld.setLastException(throwable);
    }

    @Then("the regex should contain the quoted literal marker")
    public void thenRegexShouldContainQuotedLiteralMarker() {
        assertThat(textWorld.getOutput())
                .as("output")
                .hasSize(1);
        assertThat(textWorld.getOutput().get(0))
                .as("regex")
                .contains("\\Q");
    }

    @Then("the regex should match everything under the prefix")
    public void thenRegexShouldMatchEverythingUnderPrefix() {
        assertThat(textWorld.getOutput().get(0))
                .as("regex")
                .endsWith(".*");
    }

    @When("a file {string} is saved for user {string} with content {string}")
    public void whenFileIsSaved(String filename, String userId, String content) {
        var contentStream = new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));

        var throwable = catchThrowable(() ->
                savedFile = service.save(userId, contentStream, filename, MediaType.TEXT_PLAIN, Map.of()));
        textWorld.setLastException(throwable);
    }

    @Then("the stored metadata should contain a checksum")
    public void thenStoredMetadataShouldContainChecksum() {
        assertThat(fakeTemplate.storedMetadata)
                .as("storedMetadata")
                .isInstanceOf(BasicDBObject.class);
        assertThat(((BasicDBObject) fakeTemplate.storedMetadata).getString("checksum"))
                .as("checksum")
                .isNotBlank();
    }

    @Then("the stored metadata should contain user {string}")
    public void thenStoredMetadataShouldContainUser(String userId) {
        assertThat(fakeTemplate.storedMetadata)
                .as("storedMetadata")
                .isInstanceOf(BasicDBObject.class);
        assertThat((BasicDBObject) fakeTemplate.storedMetadata)
                .containsEntry("userId", userId);
    }

    @Then("previous versions should be deleted by filename {string} excluding the stored id")
    public void thenPreviousVersionsShouldBeDeletedExcludingStoredId(String filename) {
        assertThat(fakeTemplate.deletedQuery)
                .as("deletedQuery")
                .isNotNull();

        var deleteQueryObject = fakeTemplate.deletedQuery.getQueryObject();
        assertThat(deleteQueryObject).containsEntry("filename", filename);

        @SuppressWarnings("unchecked")
        var idCriteria = (Map<String, Object>) deleteQueryObject.get("_id");
        assertThat(idCriteria).containsEntry("$ne", fakeTemplate.storedId);
    }

    @Then("the saved file should be returned")
    public void thenSavedFileShouldBeReturned() {
        assertThat(savedFile)
                .as("savedFile")
                .isNotNull();
    }

    /**
     * GridFsTemplate fake recording the interactions under test; inherited methods are never invoked because the
     * service under test overrides {@code findById()}.
     */
    private static final class RecordingGridFsTemplate extends GridFsTemplate {

        private ObjectId storedId;
        private Object storedMetadata;
        private Query deletedQuery;

        private RecordingGridFsTemplate() {
            // the overridden methods never touch the inherited fields; the converter must be non-null (asserted by
            // the parent constructor) and is mocked (interface mocking is reliable, unlike stubbing GridFsTemplate's
            // own methods on recent JDKs)
            super((MongoDatabaseFactory) null, Mockito.mock(MongoConverter.class));
        }

        @Override
        public ObjectId store(InputStream content, String filename, String contentType, Object metadata) {
            this.storedId = new ObjectId();
            this.storedMetadata = metadata;
            return this.storedId;
        }

        @Override
        public void delete(Query query) {
            this.deletedQuery = query;
        }

    }

    /**
     * Service under test with a deterministic {@code findById()} (the {@code getById()} interface default dispatches to
     * it virtually), so no Mongo connection is needed.
     */
    private static final class TestableServiceImpl extends MongoCloudFileStorageServiceImpl {

        private final CloudFile fileToReturn = CloudFile.builder().build();

        private TestableServiceImpl(RecordingGridFsTemplate template) {
            super(template);
        }

        @Override
        public Optional<CloudFile> findById(String id) {
            return Optional.of(fileToReturn);
        }

    }

}
