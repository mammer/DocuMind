package com.mammer.maambot.chat;

import com.mammer.maambot.chat.ChatDtos.ConversationResponse;
import com.mammer.maambot.chat.ChatDtos.MessageResponse;
import com.mammer.maambot.chat.ChatDtos.NewConversation;
import com.mammer.maambot.common.NotFoundException;
import com.mammer.maambot.knowledge.KnowledgeService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

@Service
public class ChatService {

    static final int HISTORY_WINDOW = 20;

    static final String SYSTEM_PROMPT = """
            You are MaamBot, a concise technical assistant.
            Answer in the language of the question. If you do not know, say so instead of guessing.
            """;

    private final ConversationRepository conversations;
    private final ChatMessageRepository messages;
    private final KnowledgeService knowledge;
    private final ChatClient chatClient;
    private final TransactionTemplate tx;

    public ChatService(ConversationRepository conversations, ChatMessageRepository messages, KnowledgeService knowledge,
                       ChatClient.Builder chatClientBuilder, TransactionTemplate tx) {
        this.conversations = conversations;
        this.messages = messages;
        this.knowledge = knowledge;
        this.chatClient = chatClientBuilder.build();
        this.tx = tx;
    }

    public ConversationResponse start(Long ownerId, NewConversation request) {
        return tx.execute(status -> {
            if (request.knowledgeBaseId() != null) {
                knowledge.getKnowledgeBase(ownerId, request.knowledgeBaseId()); // 404 if it is not the caller's
            }
            var saved = conversations.save(new Conversation(ownerId, request.knowledgeBaseId(), request.title()));
            return ConversationResponse.from(saved);
        });
    }

    public Page<ConversationResponse> list(Long ownerId, Pageable pageable) {
        return conversations.findByOwnerId(ownerId, pageable).map(ConversationResponse::from);
    }

    public List<MessageResponse> history(Long ownerId, Long conversationId) {
        find(ownerId, conversationId);
        return messages.findByConversationIdOrderByIdAsc(conversationId).stream().map(MessageResponse::from).toList();
    }

    /**
     * Stores the question, asks the model, stores the answer.
     * The model call happens outside any transaction: an LLM can take seconds, and holding a
     * database connection for that long would starve the pool under load.
     */
    public MessageResponse ask(Long ownerId, Long conversationId, String question) {
        var prompt = tx.execute(status -> {
            var conversation = find(ownerId, conversationId);
            var history = recentHistory(conversation.getId());
            messages.save(new ChatMessage(conversation.getId(), ChatMessage.Role.USER, question));
            return history;
        });

        var answer = chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .messages(prompt)
                .user(question)
                .call()
                .content();

        var saved = tx.execute(status ->
                messages.save(new ChatMessage(conversationId, ChatMessage.Role.ASSISTANT, answer == null ? "" : answer)));
        return MessageResponse.from(saved);
    }

    private List<Message> recentHistory(Long conversationId) {
        var newestFirst = messages.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, HISTORY_WINDOW));
        var history = new ArrayList<Message>(newestFirst.size());
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            var m = newestFirst.get(i);
            history.add(m.getRole() == ChatMessage.Role.USER ? new UserMessage(m.getContent()) : new AssistantMessage(m.getContent()));
        }
        return history;
    }

    private Conversation find(Long ownerId, Long conversationId) {
        return conversations.findByIdAndOwnerId(conversationId, ownerId)
                .orElseThrow(() -> new NotFoundException("Conversation", conversationId));
    }
}
