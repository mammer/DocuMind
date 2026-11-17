# Stage 1: REST API and persistence

Goal: a plain CRUD API for knowledge bases and their documents, backed by PostgreSQL.

What is in this stage:

- Two entities, `KnowledgeBase` and `Document`, with a one-to-many relation.
- The schema lives in Flyway migrations, and Hibernate only validates it (`ddl-auto: validate`).
  If the entity and the table disagree, the app refuses to start instead of silently altering tables.
- Controllers return records (`KnowledgeDtos`), never entities, so the JSON shape does not change
  when the persistence model does.
- Documents are always looked up through their knowledge base (`findByIdAndKnowledgeBaseId`), so
  `/knowledge-bases/1/documents/42` cannot return a document that belongs to knowledge base 2.
- `open-in-view` is off. Lazy loading outside a transaction fails loudly instead of firing queries
  from the view layer.
- `compose.yaml` starts Postgres (the pgvector image, which later stages need), and
  `spring-boot-docker-compose` starts it automatically on `./mvnw spring-boot:run`.
- One test boots the whole context against a real Postgres in Testcontainers, which also proves the
  migrations match the entities.

Not done yet, on purpose: input validation, consistent error bodies, security. Those are the next stages.
