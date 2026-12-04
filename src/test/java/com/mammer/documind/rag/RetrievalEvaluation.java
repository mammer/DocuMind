package com.mammer.documind.rag;

import com.mammer.documind.auth.AppUser;
import com.mammer.documind.auth.AppUserRepository;
import com.mammer.documind.knowledge.KnowledgeDtos.DocumentRequest;
import com.mammer.documind.knowledge.KnowledgeDtos.KnowledgeBaseRequest;
import com.mammer.documind.knowledge.KnowledgeService;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Runs the fixed evaluation set in {@code src/test/resources/rag-eval/eval-set.json} against the real indexing and
 * retrieval code: documents go in through {@link KnowledgeService} (so they are chunked and embedded after commit,
 * exactly like an API call), questions go through {@link Retriever#search}.
 * <p>
 * Metrics, per question: <b>hit</b> = the expected document is among the documents behind the top {@link Retriever#TOP_K}
 * chunks; <b>reciprocal rank</b> = 1 / position of the expected document (0 if missing). Averaged over the set they give
 * the hit rate (hit@4) and the mean reciprocal rank (MRR).
 */
final class RetrievalEvaluation {

    static final String DATASET = "/rag-eval/eval-set.json";

    record EvalSet(String description, List<EvalDocument> documents, List<EvalQuestion> questions) {
    }

    record EvalDocument(String key, String title, String content) {
    }

    record EvalQuestion(String question, String expected, String kind) {
    }

    record Outcome(EvalQuestion question, List<String> retrieved, int rank) {
        boolean hit() {
            return rank > 0;
        }

        double reciprocalRank() {
            return rank > 0 ? 1.0 / rank : 0;
        }
    }

    record Report(String label, List<Outcome> outcomes) {

        double hitRate() {
            return hitRate(outcomes);
        }

        double hitRate(String kind) {
            return hitRate(ofKind(kind));
        }

        double mrr() {
            return outcomes.stream().mapToDouble(Outcome::reciprocalRank).average().orElse(0);
        }

        long hits() {
            return outcomes.stream().filter(Outcome::hit).count();
        }

        List<Outcome> ofKind(String kind) {
            return outcomes.stream().filter(o -> o.question().kind().equals(kind)).toList();
        }

        List<Outcome> misses() {
            return outcomes.stream().filter(o -> !o.hit()).toList();
        }

        private static double hitRate(List<Outcome> outcomes) {
            return outcomes.stream().filter(Outcome::hit).count() / (double) Math.max(1, outcomes.size());
        }

        /** A Markdown summary, also written to {@code target/rag-eval/}. */
        String toMarkdown() {
            var md = new StringBuilder();
            md.append("# Retrieval evaluation: ").append(label).append("\n\n");
            md.append("| Questions | hit@").append(Retriever.TOP_K).append(" | hit@1 | MRR |\n|---|---|---|---|\n");
            row(md, "all", outcomes);
            for (var kind : outcomes.stream().map(o -> o.question().kind()).distinct().toList()) {
                row(md, kind, ofKind(kind));
            }
            md.append("\n| Kind | Expected | Rank | Retrieved | Question |\n|---|---|---|---|---|\n");
            for (var o : outcomes) {
                md.append("| ").append(o.question().kind())
                        .append(" | ").append(o.question().expected())
                        .append(" | ").append(o.hit() ? String.valueOf(o.rank()) : "miss")
                        .append(" | ").append(String.join(", ", o.retrieved()))
                        .append(" | ").append(o.question().question()).append(" |\n");
            }
            return md.toString();
        }

        private static void row(StringBuilder md, String name, List<Outcome> outcomes) {
            var n = outcomes.size();
            var hits = outcomes.stream().filter(Outcome::hit).count();
            var firsts = outcomes.stream().filter(o -> o.rank() == 1).count();
            var mrr = outcomes.stream().mapToDouble(Outcome::reciprocalRank).average().orElse(0);
            md.append(String.format(Locale.ROOT, "| %s (%d) | %d/%d = %.2f | %d/%d = %.2f | %.2f |%n",
                    name, n, hits, n, hits / (double) Math.max(1, n), firsts, n, firsts / (double) Math.max(1, n), mrr));
        }
    }

    private RetrievalEvaluation() {
    }

    static EvalSet load() {
        try (var in = RetrievalEvaluation.class.getResourceAsStream(DATASET)) {
            if (in == null) {
                throw new IllegalStateException("Missing evaluation set " + DATASET);
            }
            return JsonMapper.builder().build().readValue(in, EvalSet.class);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /**
     * Loads the documents into a fresh knowledge base of a fresh user, asks every question and scores the answers.
     * Fails fast if nothing got indexed, because {@link DocumentIndexer} only logs embedding failures.
     */
    static Report run(String label, EvalSet set, AppUserRepository users, KnowledgeService knowledge,
                      Retriever retriever, JdbcTemplate jdbc) {
        var owner = users.save(new AppUser("eval-" + UUID.randomUUID() + "@example.com", "not-a-real-hash")).getId();
        var kb = knowledge.createKnowledgeBase(owner, new KnowledgeBaseRequest("rag-eval", set.description())).id();

        Map<Long, String> keyById = new HashMap<>();
        for (var doc : set.documents()) {
            var saved = knowledge.addDocument(owner, kb, new DocumentRequest(doc.title(), doc.content()));
            keyById.put(saved.id(), doc.key());
        }

        var chunks = jdbc.queryForObject(
                "select count(*) from vector_store where (metadata ->> 'knowledgeBaseId')::bigint = ?", Integer.class, kb);
        if (chunks == null || chunks < set.documents().size()) {
            throw new IllegalStateException("Only " + chunks + " chunks were indexed for " + set.documents().size()
                    + " documents. Is the embedding model available?");
        }

        var outcomes = new ArrayList<Outcome>();
        for (var q : set.questions()) {
            // Several chunks can come from one document; rank documents by their best chunk.
            var retrieved = new ArrayList<>(new LinkedHashSet<>(retriever.search(kb, q.question()).stream()
                    .map(p -> keyById.getOrDefault(p.documentId(), "?"))
                    .toList()));
            outcomes.add(new Outcome(q, retrieved, retrieved.indexOf(q.expected()) + 1));
        }

        var report = new Report(label, outcomes);
        write(report);
        return report;
    }

    private static void write(Report report) {
        try {
            var dir = Path.of("target", "rag-eval");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(report.label() + ".md"), report.toMarkdown());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        System.out.println(report.toMarkdown());
    }
}
