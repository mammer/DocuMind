# Stage 2: validation, error handling and tests

Goal: make the API predictable for whoever calls it, and prove the behaviour with tests.

- Request records carry Bean Validation constraints (`@NotBlank`, `@Size`). Limits match the column sizes
  in the Flyway migration, so a long title is rejected with a 400 instead of failing in the database with a 500.
- Every error is an RFC 9457 problem detail. `ApiExceptionHandler` extends Spring's
  `ResponseEntityExceptionHandler`, so malformed JSON or a wrong HTTP method get the same shape for free.
  Validation errors add an `errors` map of field to message.
- OpenAPI description at `/v3/api-docs`, Swagger UI at `/swagger-ui.html` (springdoc).
- `KnowledgeApiTest` runs real HTTP requests through MockMvc against Postgres in Testcontainers. No mocks for
  the repository layer: the tests cover the SQL, the transactions and the JSON mapping together.
- One test checks the ownership rule from stage 1: a document id from knowledge base A returns 404 when asked
  for through knowledge base B, for both reads and deletes.
