package com.mammer.documind;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

/**
 * Deterministic stand-in for an LLM. It answers with the last user message and remembers the prompt it got,
 * so tests can assert on exactly what the application sent to the model.
 */
public class FakeChatModel implements ChatModel {

    private volatile Prompt lastPrompt;

    @Override
    public ChatResponse call(Prompt prompt) {
        this.lastPrompt = prompt;
        var question = prompt.getUserMessage().getText();
        return new ChatResponse(List.of(new Generation(new AssistantMessage("answer to: " + question))));
    }

    public List<Message> lastMessages() {
        return lastPrompt == null ? List.of() : lastPrompt.getInstructions();
    }
}
