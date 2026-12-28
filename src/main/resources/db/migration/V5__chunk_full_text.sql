-- Keyword search next to the vector search: a full-text index over the same chunks.
-- The column is generated, so PgVectorStore keeps writing its four columns and never needs to know about it,
-- and chunks that are already stored become searchable without a reindex.
-- 'english' stems words (retried and retries match) and drops stop words. Text in other languages is still
-- indexed, but mostly matches on the same word form.
alter table vector_store
    add column content_tsv tsvector generated always as (to_tsvector('english', coalesce(content, ''))) stored;

create index idx_vector_store_content_tsv on vector_store using gin (content_tsv);
