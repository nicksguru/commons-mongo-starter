Feature: MongoArrayAppender
  MongoArrayAppender should append values to array fields with a single atomic aggregation-pipeline update, treating
  missing, null, and non-array fields as empty arrays and optionally capping the array to its last N elements. A
  non-positive maxArraySize (the parameter is non-null per the @NullMarked contract) lets the array grow unbounded.
  The update is captured at the driver level, so no MongoDB connection is needed.

  Scenario: Value is appended with a single aggregation-pipeline update
    Given a MongoTemplate bound to collection "users"
    And the maximum array size is 0
    When a value "role-1" is appended to the "roles" field of the document with ID "user-1"
    Then no exception should be thrown
    And the update should target _id "user-1" in collection "users"
    And the update should consist of a single $set stage
    And the existing array should be reused when the field is an array
    And a missing, null, or non-array field should fall back to an empty array
    And the new field value should be the resolved array plus the appended value
    And the update result should report a modified count of 1

  Scenario Outline: Array is capped to its last N elements when maxArraySize is positive
    Given a MongoTemplate bound to collection "users"
    And the maximum array size is <maxArraySize>
    When a value "role-1" is appended to the "roles" field of the document with ID "user-1"
    Then no exception should be thrown
    And the update should consist of a single $set stage
    And the new field value should be sliced to the last <maxArraySize> elements

    Examples:
      | maxArraySize |
      | 1            |
      | 2            |

  Scenario Outline: Array grows unbounded when maxArraySize is not positive
    Given a MongoTemplate bound to collection "users"
    And the maximum array size is <maxArraySize>
    When a value "role-1" is appended to the "roles" field of the document with ID "user-1"
    Then no exception should be thrown
    And the update should consist of a single $set stage
    And the new field value should not be sliced

    Examples:
      | maxArraySize |
      | 0            |
      | -1           |

  Scenario: POJO value is mapped by the Mongo converter
    Given a MongoTemplate bound to collection "users"
    And the maximum array size is 0
    When a POJO value "role-1" is appended to the "roles" field of the document with ID "user-1"
    Then no exception should be thrown
    And the appended value should be mapped to a document containing code "role-1"

  Scenario: Null value is appended as a null array element
    Given a MongoTemplate bound to collection "users"
    And the maximum array size is 0
    When a null value is appended to the "roles" field of the document with ID "user-1"
    Then no exception should be thrown
    And the appended value should be a single null element

  Scenario: Zero modified count is propagated when the document is not found
    Given a MongoTemplate bound to collection "users"
    And the maximum array size is 0
    And no document matches the ID "user-1"
    When a value "role-1" is appended to the "roles" field of the document with ID "user-1"
    Then no exception should be thrown
    And the update result should report a modified count of 0
