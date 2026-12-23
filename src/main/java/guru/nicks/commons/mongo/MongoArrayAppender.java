package guru.nicks.commons.mongo;

import guru.nicks.commons.mongo.repository.EnhancedMongoRepository;

import com.mongodb.client.model.Filters;
import com.mongodb.client.result.UpdateResult;
import lombok.experimental.UtilityClass;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.convert.MongoConverter;

import java.util.Collections;
import java.util.List;

import static org.springframework.data.mongodb.core.aggregation.Fields.UNDERSCORE_ID;

/**
 * Appends a value to an array field of a document with a single atomic aggregation-pipeline update (MongoDB 4.2+).
 * <p>
 * Missing, null, and non-array fields are treated as empty arrays, unlike {@code Update.push(...)} which requires the
 * field to be pre-initialized. Works at the driver level, bypassing Spring Data entity lifecycle: audit data must be
 * assigned manually (see {@link EnhancedMongoRepository#assignAuditData}).
 */
@UtilityClass
public final class MongoArrayAppender {

    /**
     * Appends {@code fieldValue} to the {@code fieldName} array of the document with the given {@code _id}.
     *
     * @param mongoOperations supplies the DB connection and maps {@code id} and {@code fieldValue} to their Mongo
     *                        representations (as Spring Data would)
     * @param collectionName  collection name
     * @param id              document ID
     * @param fieldName       array field name
     * @param fieldValue      value to append (POJOs are mapped by {@code mongoOperations}, preserving {@code _class})
     * @param maxArraySize    if positive, caps the array to its last N elements (to prevent unbounded array growth, as
     *                        per the  MongoDB 16 MB document limit); otherwise, the array grows unbounded
     * @param <T>             array element type
     * @return update result: zero {@link UpdateResult#getModifiedCount()} means the document was not found
     */
    public static <T> UpdateResult append(MongoOperations mongoOperations, String collectionName, Object id,
            String fieldName, T fieldValue, Integer maxArraySize) {
        MongoConverter converter = mongoOperations.getConverter();

        Object mappedId = converter.convertToMongoType(id);
        Bson filter = Filters.eq(UNDERSCORE_ID, mappedId);

        Bson arrayOrEmpty = new Document("$cond", List.of(
                new Document("$isArray", "$" + fieldName),
                // existing array - use it
                "$" + fieldName,
                // missing field, or null, or non-array - use []
                List.of()));

        Object valueToAppend = converter.convertToMongoType(fieldValue);
        // append value to the resolved array
        Bson concatArrays = new Document("$concatArrays", List.of(
                arrayOrEmpty,
                // singletonList(), unlike List.of(), tolerates null values
                Collections.singletonList(valueToAppend)));

        // negative $slice (applied after $concatArrays) keeps the most recent maxArraySize elements
        Bson newValue = (maxArraySize > 0)
                ? new Document("$slice", List.of(concatArrays, -maxArraySize))
                : concatArrays;

        // aggregation-pipeline stage, not a $set update document
        Bson setStage = new Document("$set",
                new Document(fieldName, newValue));

        return mongoOperations
                .getCollection(collectionName)
                .updateOne(filter, List.of(setStage));
    }

}
