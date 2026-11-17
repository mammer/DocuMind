-- Chunk embeddings for retrieval. The layout is the one Spring AI's PgVectorStore expects
-- (id, content, metadata, embedding); Flyway owns it so it is versioned like every other table.
-- 768 dimensions = nomic-embed-text. Changing the embedding model means a new migration and a reindex.
create extension if not exists vector;

create table vector_store (
    id        uuid primary key default gen_random_uuid(),
    content   text,
    metadata  json,
    embedding vector(768)
);

create index idx_vector_store_embedding on vector_store using hnsw (embedding vector_cosine_ops);
