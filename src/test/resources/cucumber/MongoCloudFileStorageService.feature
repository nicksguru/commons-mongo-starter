Feature: MongoCloudFileStorageService
  MongoCloudFileStorageServiceImpl should list files by a literal path prefix and store files with checksum metadata
  while atomically deleting previous versions

  Scenario: Directory listing regex quotes the caller-supplied path prefix
    When the filename regex is built for path "v1.0/subdir"
    Then no exception should be thrown
    And the regex should contain the quoted literal marker
    And the regex should match everything under the prefix

  Scenario: save stores checksum metadata and atomically deletes old versions
    Given a Mongo file storage service with a recording GridFsTemplate
    When a file "docs/report.txt" is saved for user "user-1" with content "hello world"
    Then no exception should be thrown
    And the stored metadata should contain a checksum
    And the stored metadata should contain user "user-1"
    And previous versions should be deleted by filename "docs/report.txt" excluding the stored id
    And the saved file should be returned
