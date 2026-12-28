package com.mammer.documind.rag;

import com.mammer.documind.rag.Retriever.Passage;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Postgres full-text search over the chunks in {@code vector_store} (see migration V5).
 * It matches words, so exact terms such as error codes and setting names count for what they are.
 */
@Component
class KeywordSearch {

    /**
     * {@code plainto_tsquery} parses any user input safely but joins the words with AND, and a whole question almost
     * never matches a chunk word for word. The words are joined with OR instead, and the ranking sorts out the rest.
     * A question made only of stop words gives an empty query, which matches nothing.
     * <p>
     * Equal ranks are common with short texts. The 1 in {@code ts_rank_cd} divides by the (log) text length, which
     * separates most of them, and the rest fall back to document order. Ordering by the chunk's random UUID alone
     * would give different results after every reindex.
     */
    private static final String SQL = """
            with q as (select replace(plainto_tsquery('english', :question)::text, ' & ', ' | ')::tsquery as query)
            select id, content, (metadata ->> 'documentId')::bigint as document_id, metadata ->> 'title' as title,
                   ts_rank_cd(content_tsv, q.query, 1) as score
            from vector_store, q
            where (metadata ->> 'knowledgeBaseId')::bigint = :knowledgeBaseId
              and content_tsv @@ q.query
            order by score desc, document_id, (metadata ->> 'chunk_index')::int, id
            limit :limit
            """;

    private final JdbcClient jdbc;

    KeywordSearch(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Best keyword matches from one knowledge base only, for the same reason as in {@link Retriever}. */
    List<Passage> search(Long knowledgeBaseId, String question, int limit) {
        return jdbc.sql(SQL)
                .param("question", question)
                .param("knowledgeBaseId", knowledgeBaseId)
                .param("limit", limit)
                .query((rs, row) -> new Passage(rs.getString("id"), rs.getLong("document_id"), rs.getString("title"),
                        rs.getString("content"), rs.getDouble("score")))
                .list();
    }
}
