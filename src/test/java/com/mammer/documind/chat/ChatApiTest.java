package com.mammer.documind.chat;

import com.mammer.documind.FakeChatModel;
import com.mammer.documind.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.mammer.documind.ApiTestSupport.as;
import static com.mammer.documind.ApiTestSupport.registerUser;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ChatApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    FakeChatModel model;

    String token;

    @BeforeEach
    void signIn() throws Exception {
        token = registerUser(mvc);
    }

    @Test
    void storesBothSidesOfTheConversationAndSendsHistoryToTheModel() throws Exception {
        var conversation = startConversation("{\"title\": \"Java questions\"}");

        ask(conversation, "What is a record?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.content").value("answer to: What is a record?"));
        ask(conversation, "And a sealed interface?").andExpect(status().isOk());

        // system prompt, first question, first answer, second question
        assertThat(model.lastMessages()).extracting(m -> m.getMessageType())
                .containsExactly(MessageType.SYSTEM, MessageType.USER, MessageType.ASSISTANT, MessageType.USER);

        mvc.perform(as(token, get("/api/conversations/" + conversation + "/messages")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].role").value("USER"))
                .andExpect(jsonPath("$[3].content").value("answer to: And a sealed interface?"));
    }

    @Test
    void cannotReadOrWriteSomeoneElsesConversation() throws Exception {
        var conversation = startConversation("{\"title\": \"private\"}");
        var intruder = registerUser(mvc);

        mvc.perform(as(intruder, get("/api/conversations/" + conversation + "/messages"))).andExpect(status().isNotFound());
        mvc.perform(as(intruder, post("/api/conversations/" + conversation + "/messages")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\": \"hi\"}")))
                .andExpect(status().isNotFound());
    }

    @Test
    void cannotAttachSomeoneElsesKnowledgeBase() throws Exception {
        var other = registerUser(mvc);
        var location = mvc.perform(as(other, post("/api/knowledge-bases")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"theirs\"}")))
                .andReturn().getResponse().getHeader("Location");
        var theirKnowledgeBase = location.substring(location.lastIndexOf('/') + 1);

        mvc.perform(as(token, post("/api/conversations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"sneaky\", \"knowledgeBaseId\": " + theirKnowledgeBase + "}")))
                .andExpect(status().isNotFound());
    }

    private String startConversation(String body) throws Exception {
        var json = mvc.perform(as(token, post("/api/conversations").contentType(MediaType.APPLICATION_JSON).content(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.replaceAll(".*\"id\":(\\d+).*", "$1");
    }

    private org.springframework.test.web.servlet.ResultActions ask(String conversation, String question) throws Exception {
        return mvc.perform(as(token, post("/api/conversations/" + conversation + "/messages")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\": \"" + question + "\"}")));
    }
}
