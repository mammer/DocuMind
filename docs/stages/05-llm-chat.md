# Stage 5: chat with an LLM

Goal: conversations with a language model, stored per user, with history sent back to the model.

- Spring AI 2.0 `ChatClient` on top of Ollama, so it runs locally with no API key
  (`ollama pull llama3.2`). The model name and URL come from `DOCUMIND_CHAT_MODEL` and `OLLAMA_BASE_URL`.
  Switching to another provider means swapping the starter dependency and its properties; the service
  code only knows `ChatClient`.
- `conversation` and `chat_message` tables (`V3`). A conversation can be linked to one of the user's
  knowledge bases. Stage 6 uses that link for retrieval.
- Each call sends a fixed system prompt plus the last 20 messages, then the new question.
- The model call runs outside the database transaction (`TransactionTemplate` around the reads and writes only).
  A slow model then cannot hold a connection from the pool while it is thinking.
- Ownership works as in stage 3: someone else's conversation, or attaching someone else's knowledge base, gives 404.

Tests replace the model with `FakeChatModel`, which echoes the question and records the prompt it received.
That makes it possible to assert the exact message sequence (system, user, assistant, user) sent to the model.
I have not benchmarked answer quality here; this stage is about the plumbing.
