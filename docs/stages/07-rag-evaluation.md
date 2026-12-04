# Stage 7: measuring retrieval

Goal: a number for "does retrieval find the right document?", so that later changes to chunking, the similarity
threshold, the model or the search method can be judged by measurement instead of by feel.

What was added:

- A fixed evaluation set, [`src/test/resources/rag-eval/eval-set.json`](../../src/test/resources/rag-eval/eval-set.json):
  8 short, invented engineering notes and 24 questions, each with the key of the document that answers it.
  Some documents are close neighbours on purpose (migrations vs backups, HTTP caching vs CDN, retries vs timeouts).
  16 questions are **lexical** (they reuse the document's words); 8 are **paraphrases** (same meaning, different
  words), which is where an embedding model has to earn its keep.
- `RetrievalEvaluation`, a small harness. It loads the documents through `KnowledgeService`, so they are chunked
  and embedded after commit exactly as in an API call. It then sends every question through `Retriever.search`
  and scores the result:
  - **hit@4**: the expected document is among the documents behind the top 4 chunks (4 = `Retriever.TOP_K`).
  - **hit@1**: it is the first one.
  - **MRR** (mean reciprocal rank): 1 for first place, 1/2 for second, 0 for a miss, averaged.

  Each run writes a Markdown report with every question's ranking to `target/rag-eval/`.
- `RetrievalEvaluationTest` runs in `./mvnw verify`, with the deterministic `FakeEmbeddingModel` and Postgres
  from Testcontainers.
- `OllamaRetrievalEvaluationTest` runs the same set with the real `nomic-embed-text` model. It is tagged `ollama`,
  excluded from the default build and run with a Maven profile:

  ```bash
  ollama pull nomic-embed-text
  ./mvnw test -Prag-eval-ollama
  ```

## Results

| Embeddings | hit@4 | hit@1 | MRR | Lexical hit@4 | Paraphrase hit@4 |
|---|---|---|---|---|---|
| Fake (bag of words, in `verify`) | 14/24 = 0.58 | 13/24 = 0.54 | 0.56 | 12/16 | 2/8 |
| `nomic-embed-text` (Ollama 0.34.4) | 24/24 = 1.00 | 22/24 = 0.92 | 0.95 | 16/16 | 8/8 |

## Thresholds, and why

- **Fake embeddings: 14/24 overall and 12/16 lexical, which is exactly the measured baseline.** The fake model is
  deterministic, so the numbers come out the same on every run, whether the test runs alone or with the rest of
  the suite. Losing even one question therefore means a code change altered retrieval behaviour, and the build
  should say so. When a change improves the numbers, the thresholds go up in the same commit.
- **Real embeddings: 0.75 hit@4.** This one is a floor rather than a baseline. Real embeddings can move slightly
  between model and Ollama versions, and this run is mainly a measurement. With a semantic model, at least 3
  questions out of 4 should find their document, paraphrases included.

## What the numbers say

- With the fake model, **every lexical miss is an empty result**, not a wrong ranking. The question is short, the
  document is long, so their bag-of-words cosine similarity falls under `Retriever.MIN_SIMILARITY` (0.3) and
  nothing comes back at all. Real embeddings never got near that threshold here: every question got 4 results.
  So the threshold is a model-specific value and deserves its own measurement before anyone tunes it.
- The real model finds every document within the top 4. The two places where it does not rank the right one
  first are both paraphrases: the CDN question ranks third, and the browser-caching question loses to the CDN
  note. Hybrid search or re-ranking would be tested against exactly these cases.
- **Limits.** 8 documents with top-4 retrieval means half the corpus comes back for each question, so hit@4
  saturates easily. hit@1 and MRR are the more telling numbers for now. The set measures retrieval only, not
  whether the generated answer is correct or faithful to the passages. A larger set, with documents long
  enough to split into several chunks, is the natural next step.
