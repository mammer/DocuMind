package com.mammer.documind;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Deterministic stand-in for an LLM. It answers with the last user message and remembers the prompt it got,
 * so tests can assert on exactly what the application sent to the model.
 */
public class FakeChatModel implements ChatModel {

    private volatile Prompt lastPrompt;

    private final AtomicBoolean failNextStream = new AtomicBoolean();

    @Override
    public ChatResponse call(Prompt prompt) {
        this.lastPrompt = prompt;
        var question = prompt.getUserMessage().getText();
        return new ChatResponse(List.of(new Generation(new AssistantMessage("answer to: " + question))));
    }

    /**
     * Streams the same answer as {@link #call}, one word per chunk (spaces kept), so tests can check
     * that chunks arrive separately and join back into the full answer. After {@link #failNextStream()}
     * the next stream sends its first chunk and then fails.
     */
    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        this.lastPrompt = prompt;
        var answer = "answer to: " + prompt.getUserMessage().getText();
        var chunks = Flux.fromArray(answer.split("(?<= )")).map(FakeChatModel::chunk);
        if (failNextStream.getAndSet(false)) {
            return chunks.take(1).concatWith(Flux.error(new IllegalStateException("model went away")));
        }
        return chunks;
    }

    public void failNextStream() {
        failNextStream.set(true);
    }

    private static ChatResponse chunk(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    public List<Message> lastMessages() {
        return lastPrompt == null ? List.of() : lastPrompt.getInstructions();
    }
}
