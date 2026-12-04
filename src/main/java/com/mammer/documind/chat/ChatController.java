package com.mammer.documind.chat;

import com.mammer.documind.auth.CurrentUser;
import com.mammer.documind.chat.ChatDtos.ConversationResponse;
import com.mammer.documind.chat.ChatDtos.MessageResponse;
import com.mammer.documind.chat.ChatDtos.NewConversation;
import com.mammer.documind.chat.ChatDtos.Question;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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
}
