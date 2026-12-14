package com.mammer.documind.chat;

import com.mammer.documind.auth.CurrentUser;
import com.mammer.documind.chat.ChatDtos.ConversationResponse;
import com.mammer.documind.chat.ChatDtos.MessageResponse;
import com.mammer.documind.chat.ChatDtos.NewConversation;
import com.mammer.documind.chat.ChatDtos.Question;
import com.mammer.documind.chat.ChatService.StreamEvent;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/conversations")
public class ChatController {

    private final ChatService chat;

    public ChatController(ChatService chat) {
        this.chat = chat;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationResponse start(@CurrentUser Long userId, @Valid @RequestBody NewConversation request) {
        return chat.start(userId, request);
    }

    @GetMapping
    public Page<ConversationResponse> list(@CurrentUser Long userId, @PageableDefault(size = 20) Pageable pageable) {
        return chat.list(userId, pageable);
    }

    @GetMapping("/{id}/messages")
    public List<MessageResponse> history(@CurrentUser Long userId, @PathVariable Long id) {
        return chat.history(userId, id);
    }

    @PostMapping("/{id}/messages")
    public MessageResponse ask(@CurrentUser Long userId, @PathVariable Long id, @Valid @RequestBody Question question) {
        return chat.ask(userId, id, question.content());
    }

    /**
     * The same question as {@link #ask}, answered as server-sent events: one {@code sources} event,
     * a {@code token} event per chunk of text, then {@code done} with the stored message
     * (or {@code error} if the model fails part-way).
     */
    @PostMapping(path = "/{id}/messages/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Object>> askStreaming(@CurrentUser Long userId, @PathVariable Long id,
                                                      @Valid @RequestBody Question question) {
        return chat.askStreaming(userId, id, question.content()).map(ChatController::toSse);
    }

    private static ServerSentEvent<Object> toSse(StreamEvent event) {
        return switch (event) {
            case StreamEvent.Sources s -> sse("sources", s.sources());
            case StreamEvent.Token t -> sse("token", Map.of("text", t.text()));
            case StreamEvent.Done d -> sse("done", d.message());
            case StreamEvent.Failed f -> sse("error", Map.of("detail", f.detail()));
        };
    }

    private static ServerSentEvent<Object> sse(String name, Object data) {
        return ServerSentEvent.builder(data).event(name).build();
    }
}
