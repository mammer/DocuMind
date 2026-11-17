# Stage 6: retrieval-augmented answers

Goal: answers grounded in the user's own documents, with citations, without leaking data between users.

How it works:

1. When a document is saved, `KnowledgeService` publishes `DocumentAdded`. `DocumentIndexer` listens with
   `@TransactionalEventListener`, so it only runs after the commit: a rolled-back insert never reaches the index,
   and the embedding calls do not keep the transaction open.
2. The text is split into chunks of about 400 tokens (`TokenTextSplitter`), embedded with Ollama
   (`nomic-embed-text`, 768 dimensions) and stored in pgvector with metadata `knowledgeBaseId`, `documentId`, `title`.
3. When a conversation is linked to a knowledge base, each question retrieves the 4 nearest chunks above a
   similarity of 0.3, **filtered by that knowledge base id**. All users share one vector table, so that filter
   is what keeps their data apart; there is a test that checks it.
4. The chunks go into the system prompt as numbered passages, with the instruction to cite them and to say
   when the documents do not cover the question. The response lists the source documents.

Decisions worth calling out:

- The `vector_store` table is created by Flyway (`V4`), not by Spring AI at startup (`initialize-schema: false`).
  The schema is versioned with the rest, and the HNSW cosine index is explicit.
- Deleting a document or a knowledge base deletes its chunks (also after commit).
- If embedding fails (Ollama down, model not pulled), the document is still saved and a warning is logged.
  `POST /api/knowledge-bases/{id}/reindex` rebuilds the chunks for one knowledge base. I checked this path
  by hand with the compose stack and no embedding model available.

Tests use `FakeEmbeddingModel`, a bag-of-words hash into 768 dimensions. Texts that share words land close
together, which is enough to test retrieval, filtering, deletion and reindexing deterministically.
Known limits: sources are returned with the answer but not stored in history, and there is no evaluation of
answer quality yet.
