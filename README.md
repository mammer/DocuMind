# DocuMind

*Formerly MaamBot.*

A Spring Boot backend that answers questions about your own documents and archives. You create a knowledge base,
add documents, open a conversation and ask questions; the answer comes from a local LLM, grounded in the
passages it retrieved from your documents, and tells you which documents it used.

I built it in stages, each one a tagged commit with a short write-up. You can read the project
the way it grew, from a plain CRUD API to retrieval-augmented generation, and check out any stage to see
the code at that point.

## Stages

| Tag | What it adds | Notes |
|---|---|---|
| `stage-1` | REST API for knowledge bases and documents, JPA, PostgreSQL, Flyway | [01](docs/stages/01-rest-and-persistence.md) |
| `stage-2` | Bean Validation, RFC 9457 problem details, OpenAPI, MockMvc + Testcontainers tests | [02](docs/stages/02-validation-errors-and-tests.md) |
| `stage-3` | Register/login, JWT with Spring Security's resource server, per-user ownership | [03](docs/stages/03-security.md) |
| `stage-4` | Layered Docker image, compose stack, health probes, GitHub Actions | [04](docs/stages/04-delivery.md) |
| `stage-5` | Conversations with an LLM through Spring AI and Ollama | [05](docs/stages/05-llm-chat.md) |
| `stage-6` | Chunking, embeddings in pgvector, filtered retrieval, cited answers | [06](docs/stages/06-rag.md) |
| `stage-7` | Retrieval evaluation: fixed question set, hit rate and MRR, fake and real embeddings | [07](docs/stages/07-rag-evaluation.md) |
| `stage-8` | Streaming answers over server-sent events, with the sources sent first | [08](docs/stages/08-streaming.md) |

```bash
git checkout stage-3   # the code exactly as it was after stage 3
```

The stage tags predate the rename, so their code still uses the old name: package `com.mammer.maambot`,
`MAAMBOT_*` environment variables and a `maambot` database.

## Architecture

```mermaid
flowchart LR
    client[HTTP client] -->|JWT| api[Spring MVC controllers]
    api --> knowledge[KnowledgeService]
    api --> chat[ChatService]
    knowledge --> pg[(PostgreSQL)]
    knowledge -. DocumentAdded / Removed<br/>after commit .-> indexer[DocumentIndexer]
    indexer -->|chunks + embeddings| vec[(pgvector<br/>vector_store)]
    indexer --> ollamaE[Ollama<br/>nomic-embed-text]
    chat --> retriever[Retriever]
    retriever -->|filter: knowledgeBaseId| vec
    chat -->|system prompt + history + passages| ollamaC[Ollama<br/>llama3.2]
    chat --> pg
```

The code is organised by feature (`knowledge`, `auth`, `chat`, `rag`, `common`) rather than by layer.
The schema is owned by Flyway, the vector table included. Hibernate only validates it.

## Stack

Java 21, Spring Boot 4.0, Spring Data JPA, Spring Security (OAuth2 resource server, JWT), Flyway,
PostgreSQL 17 with pgvector, Spring AI 2.0 with Ollama, springdoc OpenAPI, JUnit 5, Testcontainers,
Docker, GitHub Actions.

## Running it

You need Java 21 and Docker. For the AI parts, install [Ollama](https://ollama.com) and pull the two models:

```bash
ollama pull llama3.2
ollama pull nomic-embed-text
```

Then start the API. Spring Boot starts Postgres from `compose.yaml` by itself:

```bash
./mvnw spring-boot:run
```

Or run everything in containers:

```bash
docker compose --profile app up --build
```

The API is on http://localhost:8080 and Swagger UI is at http://localhost:8080/swagger-ui.html.
Configuration comes from environment variables, listed in [`.env.example`](.env.example). Set
`DOCUMIND_JWT_SECRET` (`openssl rand -base64 32`) for anything beyond a local run.

### Upgrading from the MaamBot name

The rename changed names that a local setup may depend on:

- **Environment variables** `MAAMBOT_JWT_SECRET`, `MAAMBOT_CHAT_MODEL` and `MAAMBOT_EMBEDDING_MODEL` are now
  `DOCUMIND_*`. Rename them in your `.env` or shell; the old names are ignored.
- **Database** name, user and password are now `documind`, and the compose project is pinned to `documind`.
  Compose never used a named volume, so nothing is migrated: the first start creates a fresh, empty `documind`
  database (Flyway recreates the schema). Old data stays in the old `maambot` containers until you remove them
  with `docker compose -p maambot down -v`.
- **JWT issuer** is now `documind`, so tokens issued under the old name are rejected. Log in again.

### A quick session

```bash
TOKEN=$(curl -s localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"me@example.com","password":"a long enough password"}' | jq -r .accessToken)

curl -s localhost:8080/api/knowledge-bases -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"name":"Spring notes"}'

curl -s localhost:8080/api/knowledge-bases/1/documents -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"title":"Transactions","content":"Use readOnly = true on query methods so Hibernate skips dirty checking..."}'

curl -s localhost:8080/api/conversations -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"title":"Questions","knowledgeBaseId":1}'

curl -s localhost:8080/api/conversations/1/messages -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"content":"Why mark query methods read-only?"}'
```

The last call returns the answer plus a `sources` list with the documents that were used.
To get the answer as it is written instead, post the same body to `/messages/stream`
(see [stage 8](docs/stages/08-streaming.md) for the events):

```bash
curl -N localhost:8080/api/conversations/1/messages/stream -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"content":"Why mark query methods read-only?"}'
```

## Tests

```bash
./mvnw verify
```

27 integration tests run against a real Postgres (pgvector image) in Testcontainers, so Docker has to be running.
The LLM and the embedding model are replaced by deterministic fakes (`FakeChatModel`, `FakeEmbeddingModel`).
The tests can then check the exact prompt sent to the model and which chunks were retrieved, without
depending on a model's mood.

## Retrieval evaluation

A fixed set of 8 invented documents and 24 questions ([`eval-set.json`](src/test/resources/rag-eval/eval-set.json))
measures whether retrieval finds the document that answers each question. 16 questions reuse the document's
words and 8 are paraphrases. Measured on this set:

| Embeddings | hit@4 | hit@1 | MRR | Paraphrases hit@4 |
|---|---|---|---|---|
| Fake bag-of-words model (runs in `./mvnw verify`) | 0.58 | 0.54 | 0.56 | 2/8 |
| `nomic-embed-text` through Ollama | 1.00 | 0.92 | 0.95 | 8/8 |

The fake-model run is deterministic and is part of the build. Its threshold is the baseline itself, so any
change that loses a question fails the build. The real-model run needs Ollama and is opt-in:

```bash
ollama pull nomic-embed-text
./mvnw test -Prag-eval-ollama
```

Each run writes a per-question report to `target/rag-eval/`. The set measures retrieval only, not the quality
of the generated answer. The details and the reasoning behind the thresholds are in [stage 7](docs/stages/07-rag-evaluation.md).

## What I learned

- Spring Boot 4 split auto-configuration into many small modules. Flyway, for example, needs
  `spring-boot-starter-flyway` now, and test slices like MockMvc have their own test starters.
  Most of my upgrade errors came from that, not from my code.
- An LLM call should not sit inside a database transaction. `ChatService` reads and writes in short transactions
  and calls the model between them. Indexing listens *after commit* for the same reason.
- In a shared vector table, the metadata filter is the security boundary. I treat it like a `WHERE owner_id = ?`
  and test it the same way.
- Owning the vector schema in Flyway instead of letting the library create it at startup keeps the
  database reproducible, and it makes the embedding dimension an explicit, versioned decision.
- Measure before tuning. The evaluation showed that the 0.3 similarity cut-off, not the ranking, causes every miss
  with the fake model, while real embeddings never got near it. It is a model-specific number, not a universal one.
- Fakes beat mocks for AI code. A fake model that records its prompt gave me more useful assertions than
  stubbing `ChatClient` calls.

## What is next

Keeping citations in the stored history, and hybrid search or re-ranking, judged
against the stage 7 evaluation (hit@1 and MRR on the paraphrased questions are where there is room to improve).

## License

[MIT](LICENSE)
