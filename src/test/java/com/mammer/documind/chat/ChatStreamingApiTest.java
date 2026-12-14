package com.mammer.documind.chat;

import com.jayway.jsonpath.JsonPath;
import com.mammer.documind.FakeChatModel;
import com.mammer.documind.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;

import static com.mammer.documind.ApiTestSupport.as;
import static com.mammer.documind.ApiTestSupport.registerUser;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ChatStreamingApiTest {

    static final String FLYWAY = """
            Flyway applies versioned SQL migrations in order. Each migration file is named V1__name.sql, \
            V2__name.sql and so on, and Flyway records applied migrations in its schema history table.""";

    @Autowired
    MockMvc mvc;

    @Autowired
    FakeChatModel model;

    String token;

    @BeforeEach
    void signIn() throws Exception {
        token = registerUser(mvc);
    }

    record Event(String name, String data) {
    }

    @Test
    void streamsTheAnswerInChunksThenStoresItWhole() throws Exception {
        var conversation = startConversation("{\"title\": \"streaming\"}");

        var events = stream(conversation, "What is a record?");

        assertThat(events).extracting(Event::name).first().isEqualTo("sources");
        assertThat(events).extracting(Event::name).last().isEqualTo("done");
        var tokens = events.stream().filter(e -> e.name().equals("token"))
                .map(e -> JsonPath.<String>read(e.data(), "$.text")).toList();
        assertThat(tokens).hasSizeGreaterThan(1);
        assertThat(String.join("", tokens)).isEqualTo("answer to: What is a record?");

        var done = events.getLast().data();
        assertThat(JsonPath.<String>read(done, "$.role")).isEqualTo("ASSISTANT");
        assertThat(JsonPath.<String>read(done, "$.content")).isEqualTo("answer to: What is a record?");

        mvc.perform(as(token, get("/api/conversations/" + conversation + "/messages")))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].content").value("answer to: What is a record?"));
    }

    @Test
    void sendsTheSourcesBeforeAnyText() throws Exception {
        var kb = createKnowledgeBase();
        var document = addDocument(kb, "Flyway basics", FLYWAY);
        var conversation = startConversation("{\"title\": \"rag\", \"knowledgeBaseId\": " + kb + "}");

        var events = stream(conversation, "How does Flyway name and record versioned migrations?");

        var sources = events.getFirst();
        assertThat(sources.name()).isEqualTo("sources");
        assertThat(JsonPath.<Integer>read(sources.data(), "$[0].documentId")).isEqualTo(Integer.parseInt(document));
        assertThat(model.lastMessages().getFirst().getText()).contains("[1] Flyway basics");
        assertThat(JsonPath.<Integer>read(events.getLast().data(), "$.sources.length()")).isEqualTo(1);
    }

    @Test
    void aModelFailureEndsWithAnErrorEventAndStoresNoAnswer() throws Exception {
        var conversation = startConversation("{\"title\": \"flaky\"}");
        model.failNextStream();

        var events = stream(conversation, "Will this work?");

        assertThat(events).extracting(Event::name).containsExactly("sources", "token", "error");
        mvc.perform(as(token, get("/api/conversations/" + conversation + "/messages")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].role").value("USER"));
    }

    @Test
    void someoneElsesConversationIsA404BeforeAnyStreamStarts() throws Exception {
        var conversation = startConversation("{\"title\": \"private\"}");
        var intruder = registerUser(mvc);

        mvc.perform(as(intruder, streamRequest(conversation, "hi")))
                .andExpect(request().asyncNotStarted())
                .andExpect(status().isNotFound());
    }

    @Test
    void needsATokenAndAQuestion() throws Exception {
        var conversation = startConversation("{\"title\": \"checks\"}");

        mvc.perform(streamRequest(conversation, "hi")).andExpect(status().isUnauthorized());
        mvc.perform(as(token, streamRequest(conversation, " "))).andExpect(status().isBadRequest());
    }

    private List<Event> stream(String conversation, String question) throws Exception {
        var started = mvc.perform(as(token, streamRequest(conversation, question)))
                .andExpect(request().asyncStarted())
                .andReturn();
        var body = mvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn().getResponse().getContentAsString();
        return parse(body);
    }

    /** Minimal SSE parser: blank line ends an event; only the "event" and "data" fields are used here. */
    private static List<Event> parse(String body) {
        var events = new ArrayList<Event>();
        String name = null;
        var data = new StringBuilder();
        for (var line : (body + "\n\n").split("\n", -1)) {
            if (line.isEmpty()) {
                if (name != null || !data.isEmpty()) {
                    events.add(new Event(name, data.toString()));
                }
                name = null;
                data.setLength(0);
            } else if (line.startsWith("event:")) {
                name = line.substring("event:".length()).strip();
            } else if (line.startsWith("data:")) {
                if (!data.isEmpty()) {
                    data.append('\n');
                }
                data.append(line.substring("data:".length()));
            }
        }
        return events;
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder streamRequest(
            String conversation, String question) {
        return post("/api/conversations/" + conversation + "/messages/stream")
                .accept(MediaType.TEXT_EVENT_STREAM)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\": \"" + question + "\"}");
    }

    private String startConversation(String body) throws Exception {
        var json = mvc.perform(as(token, post("/api/conversations").contentType(MediaType.APPLICATION_JSON).content(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.replaceAll("^\\{\"id\":(\\d+).*", "$1");
    }

    private String createKnowledgeBase() throws Exception {
        var location = mvc.perform(as(token, post("/api/knowledge-bases")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"stream notes\"}")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        return location.substring(location.lastIndexOf('/') + 1);
    }

    private String addDocument(String kb, String title, String text) throws Exception {
        var json = mvc.perform(as(token, post("/api/knowledge-bases/" + kb + "/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"" + title + "\", \"content\": \"" + text + "\"}")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.replaceAll("^\\{\"id\":(\\d+).*", "$1");
    }
}
