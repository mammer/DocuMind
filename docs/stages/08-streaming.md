# Stage 8: streaming answers over SSE

Goal: show the answer while the model is still writing it, instead of waiting several seconds for the whole thing.

What was added:

- `POST /api/conversations/{id}/messages/stream` takes the same body as the normal "ask" endpoint and answers
  with `text/event-stream`. The events are:
  - `sources`: the documents used as context (an empty list without a knowledge base). It comes first, so a
    client can show the citations before the text arrives.
  - `token`: `{"text": "..."}` for each chunk the model produces.
  - `done`: the stored assistant message, in the same shape as the normal endpoint returns.
  - `error`: `{"detail": "..."}` if the model fails part-way. Nothing comes after it.
- `ChatService` now has one `prepare` step shared by both endpoints. It checks ownership, stores the question,
  loads the history and runs retrieval. The streaming method calls it *before* returning the `Flux`, so someone
  else's conversation is still a plain 404, with no half-open stream. The other rule from stage 5 still holds:
  no transaction stays open while the model is writing.
- The answer is collected while it streams and stored once, when the model has finished. If the model fails,
  only the question stays in the history, the same as with the non-streaming endpoint. If the client disconnects,
  Spring MVC cancels the subscription and no answer is stored (this case has no test). That seemed better than
  keeping half an answer that the next question would then send back to the model as history.
- `spring.mvc.async.request-timeout` is set to 2 minutes. A stream is an async request, and Tomcat's default
  of 30 seconds could cut off a long answer from a local model running on a CPU.
- The controller is plain Spring MVC that returns a `Flux<ServerSentEvent>`. Spring AI already brings in Reactor,
  so this needed no WebFlux and no new dependency.

## Trying it

```bash
curl -N localhost:8080/api/conversations/1/messages/stream \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"content":"Why mark query methods read-only?"}'
```

`-N` turns off curl's buffering so the events show up as they arrive.

## Tests

`FakeChatModel` now streams too: it sends its echo answer one word per chunk, and it can be told to fail after the
first chunk. `ChatStreamingApiTest` (5 tests) checks that:

- the events come in the order `sources`, several `token`s, then `done`, and the tokens join back into the full answer
  that ends up in the history;
- with a knowledge base, the `sources` event names the right document before any text;
- a model failure ends with `error`, and only the question is stored;
- another user's conversation is a 404 and no stream starts;
- no token gives 401 and a blank question gives 400.

With these, `./mvnw verify` runs 27 tests. I have only tested streaming with the fake model so far, not against
a real Ollama chat model.
