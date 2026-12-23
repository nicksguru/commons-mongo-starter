package guru.nicks.commons.cucumber;

import guru.nicks.commons.cucumber.world.TextWorld;
import guru.nicks.commons.mongo.MongoArrayAppender;

import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.result.UpdateResult;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.RequiredArgsConstructor;
import org.bson.BsonDocument;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.DbRefResolver;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Step definitions for testing
 * {@link MongoArrayAppender#append(MongoOperations, String, Object, String, Object, Integer)}. The aggregation-pipeline
 * update is captured at the driver level (mocked {@link MongoCollection}), while ID and value mapping is done by a real
 * {@link MappingMongoConverter} - so no MongoDB connection is needed. MongoDB itself would only execute the
 * already-asserted pipeline stages.
 */
@RequiredArgsConstructor
public class MongoArrayAppenderSteps {

    // DI
    private final TextWorld textWorld;

    private String collectionName;
    private String fieldName;
    private Integer maxArraySize;
    private Object appendedValue;

    private StubMongoTemplate mongoTemplate;
    private MappingMongoConverter converter;
    private UpdateResult resultToReturn;

    private UpdateResult updateResult;
    private BsonDocument capturedFilter;
    private List<Document> capturedPipeline;

    @Given("a MongoTemplate bound to collection {string}")
    public void aMongoTemplateBoundToCollection(String collectionName) {
        this.collectionName = collectionName;
        resultToReturn = UpdateResult.acknowledged(1L, 1L, null);

        converter = new MappingMongoConverter(mock(DbRefResolver.class), newMappingContext());
        converter.afterPropertiesSet();

        var mockedCollection = newMockedCollection();
        when(mockedCollection.updateOne(any(Bson.class), anyList())).thenAnswer(invocation -> {
            Bson rawFilter = invocation.getArgument(0);
            capturedFilter = rawFilter.toBsonDocument(Document.class, MongoClientSettings.getDefaultCodecRegistry());

            List<? extends Bson> rawPipeline = invocation.getArgument(1);
            capturedPipeline = rawPipeline.stream().map(Document.class::cast).toList();

            return resultToReturn;
        });

        mongoTemplate = new StubMongoTemplate(converter, mockedCollection);
    }

    @Given("the maximum array size is {int}")
    public void maximumArraySizeIs(int maxArraySize) {
        this.maxArraySize = maxArraySize;
    }

    @Given("no document matches the ID {string}")
    public void noDocumentMatchesTheId(String id) {
        resultToReturn = UpdateResult.acknowledged(0L, 0L, null);
    }

    @When("a value {string} is appended to the {string} field of the document with ID {string}")
    public void valueIsAppended(String value, String fieldName, String id) {
        append(fieldName, id, value);
    }

    @When("a POJO value {string} is appended to the {string} field of the document with ID {string}")
    public void pojoValueIsAppended(String code, String fieldName, String id) {
        append(fieldName, id, new TestPojo(code));
    }

    @When("a null value is appended to the {string} field of the document with ID {string}")
    public void nullValueIsAppended(String fieldName, String id) {
        append(fieldName, id, null);
    }

    @Then("the update should target _id {string} in collection {string}")
    public void theUpdateShouldTargetIdInCollection(String id, String collectionName) {
        assertThat(mongoTemplate.getRequestedCollectionName())
                .as("requested collection")
                .isEqualTo(collectionName);

        assertThat(capturedFilter)
                .as("captured filter")
                .containsKey("_id");
        assertThat(capturedFilter.getString("_id").getValue())
                .as("mapped _id")
                .isEqualTo(id);
    }

    @Then("the update should consist of a single $set stage")
    public void theUpdateShouldConsistOfSingleSetStage() {
        assertThat(capturedPipeline)
                .as("captured pipeline")
                .hasSize(1);
        assertThat(capturedPipeline.get(0))
                .as("$set stage")
                .containsOnlyKeys("$set");
        assertThat((Document) capturedPipeline.get(0).get("$set"))
                .as("updated field")
                .containsOnlyKeys(fieldName);
    }

    @Then("the existing array should be reused when the field is an array")
    public void theExistingArrayShouldBeReused() {
        var condArguments = condArguments();

        assertThat(condArguments.get(0))
                .as("$isArray check")
                .isEqualTo(new Document("$isArray", "$" + fieldName));
        assertThat(condArguments.get(1))
                .as("existing array reference")
                .isEqualTo("$" + fieldName);
    }

    @Then("a missing, null, or non-array field should fall back to an empty array")
    public void aMissingOrNullOrNonArrayFieldShouldFallBackToEmptyArray() {
        assertThat((List<?>) condArguments().get(2))
                .as("fallback value")
                .isEmpty();
    }

    @Then("the new field value should be the resolved array plus the appended value")
    public void theNewFieldValueShouldBeResolvedArrayPlusAppendedValue() {
        assertThat(concatArraysArguments().get(1))
                .as("appended value")
                .isEqualTo(Collections.singletonList(converter.convertToMongoType(appendedValue)));
    }

    @Then("the new field value should be sliced to the last {int} elements")
    public void theNewFieldValueShouldBeSlicedToLastNElements(int maxArraySize) {
        var newValue = newFieldValue();

        assertThat(newValue)
                .as("$slice operator")
                .containsOnlyKeys("$slice");

        var sliceArguments = (List<?>) newValue.get("$slice");
        assertThat(sliceArguments)
                .as("$slice arguments")
                .hasSize(2);
        assertThat(sliceArguments.get(1))
                .as("negative slice size")
                .isEqualTo(-maxArraySize);
    }

    @Then("the new field value should not be sliced")
    public void theNewFieldValueShouldNotBeSliced() {
        assertThat(newFieldValue())
                .as("new field value")
                .doesNotContainKey("$slice")
                .containsKey("$concatArrays");
    }

    @Then("the appended value should be mapped to a document containing code {string}")
    public void theAppendedValueShouldBeMappedToDocument(String code) {
        assertThat(concatArraysArguments().get(1))
                .as("converted POJO")
                .isEqualTo(Collections.singletonList(new Document("code", code)));
    }

    @Then("the appended value should be a single null element")
    public void theAppendedValueShouldBeSingleNullElement() {
        var appended = (List<?>) concatArraysArguments().get(1);
        assertThat(appended)
                .as("appended element")
                .hasSize(1);
        assertThat(appended.get(0))
                .as("appended element")
                .isNull();
    }

    @Then("the update result should report a modified count of {int}")
    public void theUpdateResultShouldReportModifiedCount(int modifiedCount) {
        assertThat(updateResult)
                .as("update result")
                .isNotNull();
        assertThat(updateResult.getModifiedCount())
                .as("modified count")
                .isEqualTo(modifiedCount);
    }

    private void append(String fieldName, String id, Object value) {
        this.fieldName = fieldName;
        appendedValue = value;

        var throwable = catchThrowable(() ->
                updateResult = MongoArrayAppender.append(mongoTemplate, collectionName, id, fieldName, value,
                        maxArraySize));
        textWorld.setLastException(throwable);
    }

    private MongoMappingContext newMappingContext() {
        var mappingContext = new MongoMappingContext();
        mappingContext.afterPropertiesSet();
        return mappingContext;
    }

    @SuppressWarnings("unchecked")
    private MongoCollection<Document> newMockedCollection() {
        return mock(MongoCollection.class);
    }

    private Document newFieldValue() {
        return (Document) ((Document) capturedPipeline.get(0).get("$set")).get(fieldName);
    }

    private List<?> concatArraysArguments() {
        var concatArrays = concatArraysDoc();
        assertThat(concatArrays)
                .as("$concatArrays operator")
                .containsOnlyKeys("$concatArrays");

        return (List<?>) concatArrays.get("$concatArrays");
    }

    /**
     * The value assigned to the array field: either {@code $concatArrays} directly, or {@code $slice} of it (when
     * {@code maxArraySize} is positive). The {@code $slice} operator is applied after {@code $concatArrays}.
     */
    private Document concatArraysDoc() {
        var newValue = newFieldValue();

        return newValue.containsKey("$slice")
                ? (Document) ((List<?>) newValue.get("$slice")).get(0)
                : newValue;
    }

    /**
     * The {@code $cond} operator arguments inside {@code $concatArrays}: {@code $isArray} check, existing array
     * reference, and the fallback for missing/null/non-array fields.
     */
    private List<?> condArguments() {
        var arguments = concatArraysArguments();
        assertThat(arguments.get(0))
                .as("$cond stage")
                .isInstanceOf(Document.class);

        var cond = (Document) arguments.get(0);
        assertThat(cond)
                .as("$cond operator")
                .containsOnlyKeys("$cond");

        return (List<?>) cond.get("$cond");
    }

    /**
     * MongoTemplate stub: the code under test touches only {@code getConverter()} and {@code getCollection()}; the
     * collection name is recorded for later assertion. {@code MongoTemplate} is subclassed instead of mocked because
     * stubbing concrete-class methods on recent JDKs is unreliable (see {@link MongoCloudFileStorageServiceSteps}).
     */
    private static final class StubMongoTemplate extends MongoTemplate {

        private final MongoConverter converter;
        private final MongoCollection<Document> collection;
        private String requestedCollectionName;

        private StubMongoTemplate(MongoConverter converter, MongoCollection<Document> collection) {
            super(mock(MongoDatabaseFactory.class), converter);
            this.converter = converter;
            this.collection = collection;
        }

        @Override
        public MongoConverter getConverter() {
            return converter;
        }

        @Override
        public MongoCollection<Document> getCollection(String collectionName) {
            requestedCollectionName = collectionName;
            return collection;
        }

        public String getRequestedCollectionName() {
            return requestedCollectionName;
        }

    }

    /**
     * Unannotated POJO: the Mongo converter maps it to a plain document, exercising real Spring Data conversion.
     */
    public static class TestPojo {

        private final String code;

        public TestPojo(String code) {
            this.code = code;
        }

        public String getCode() {
            return code;
        }

    }

}
