# Stage 9: hybrid search

Goal: combine keyword search with the vector search, and use the stage 7 evaluation to see whether it helps.

What was added:

- Migration `V5` adds a generated `tsvector` column and a GIN index to `vector_store`. Postgres fills the column
  itself, so Spring AI's `PgVectorStore` does not have to know about it, and chunks that are already stored become
  searchable without a reindex. Adding the column rewrites the table, which locks it for a moment on a large one.
- `KeywordSearch` runs Postgres full-text search over the same chunks, with the same knowledge-base filter as the
  vector search. The words of the question are joined with OR: with AND, a whole question almost never matches.
- `RankFusion` merges the two lists with reciprocal rank fusion. A chunk gets `1 / (60 + rank)` from each list it
  appears in. It only looks at positions, so I did not have to invent a way to compare a cosine similarity with
  a full-text rank. 60 is the commonly used constant; I did not tune it.
- `Retriever` takes the best 20 chunks from each search, fuses them and returns the top 4 as before.
- `DOCUMIND_RETRIEVAL_MODE` selects `hybrid` (the default), `vector` (the behaviour up to stage 8) or `keyword`.

No new dependency and no extra service: it is all in the Postgres that was already there.

## Results

Same 8 documents and 24 questions as in stage 7:

| Embeddings | Mode | hit@4 | hit@1 | MRR | Paraphrase hit@1 | Paraphrase MRR |
|---|---|---|---|---|---|---|
| `nomic-embed-text` (Ollama 0.34.4) | vector | 24/24 | 22/24 | 0.95 | 6/8 | 0.85 |
| `nomic-embed-text` (Ollama 0.34.4) | hybrid | 24/24 | 23/24 | 0.97 | 7/8 | 0.91 |
| Fake (bag of words, in `verify`) | vector | 14/24 | 13/24 | 0.56 | 1/8 | 0.19 |
| Fake (bag of words, in `verify`) | hybrid | 23/24 | 21/24 | 0.92 | 5/8 | 0.75 |
| None | keyword | 23/24 | 21/24 | 0.92 | 5/8 | 0.75 |

I ran each combination three times and got the same rankings every time.

## What the numbers say

- **With real embeddings the gain is one question**, and that is too little to call hybrid search better on this
  set. The browser-caching question moved from second to first. The CDN question ("How do pictures and scripts load
  fast for people far away?") got worse, from third to fourth: its only keyword match is "scripts", which points
  to the *migrations* note.
- The big jump with the fake model says little about real use. That model only matches words, and the 0.3 similarity
  cut-off was hiding most of its results. Keyword search has no cut-off, so it fills exactly that gap.
- Keyword search alone does well here, because the set is small and 16 of the 24 questions reuse the document's words.
- I kept hybrid as the default because it should help with exact terms such as error codes and setting names.
  That is a reason, not a measurement: the evaluation set has no question of that kind yet.

## A bug the evaluation caught

In my first version, keyword search gave 20/24 hit@1 in one run and 21/24 in the next, on the same text. Short texts
often get exactly the same full-text rank, and I was breaking ties by chunk id, which is a random UUID, so the order
changed with every indexing. The rank is now divided by the text length, which separates most ties, and
the rest fall back to document order. Without that fix the build would have failed at random.

## Limits

- **More noise in the prompt.** The vector search drops anything under 0.3 similarity. A keyword match has no such
  floor, so a question that shares one ordinary word with a document can now bring that document in as a passage.
  The prompt still tells the model to say when the passages do not cover the question.
- **English only, in practice.** The index uses Postgres' `english` configuration. Other languages are indexed, but
  without proper stemming or stop words.
- Postgres' ranking does not know that a rare word says more than a common one, as BM25 does.
- Re-ranking with a second model is not done. A larger set, with exact-term questions and longer documents, should
  come first, because this one is close to its ceiling.

## Tests

`./mvnw verify` now runs 43 tests. New are `RankFusionTest` (4, plain unit tests) and `KeywordSearchTest` (10: exact
codes, word forms, isolation between knowledge bases, stable ties, stop words and hostile input). The evaluation runs
once per mode, and each mode has its own measured baseline as the threshold.
