package com.mammer.documind.rag;

import com.mammer.documind.FakeChatModel;
import com.mammer.documind.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.mammer.documind.ApiTestSupport.as;
import static com.mammer.documind.ApiTestSupport.registerUser;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class RagApiTest {

    static final String FLYWAY = """
            Flyway applies versioned SQL migrations in order. Each migration file is named V1__name.sql,
            V2__name.sql and so on, and Flyway records applied migrations in its schema history table.""";

    static final String PIZZA = """
            A Neapolitan pizza dough needs flour, water, salt and yeast, and a very hot oven for about ninety seconds.""";

    @Autowired
    MockMvc mvc;

    @Autowired
    FakeChatModel model;

    @Autowired
    JdbcTemplate jdbc;

    String token;

    @BeforeEach
    void signIn() throws Exception {
        token = registerUser(mvc);
    }

    @Test
    void answersFromTheRightDocumentAndCitesIt() throws Exception {
        var kb = createKnowledgeBase(token, "notes");
        var flywayDoc = addDocument(token, kb, "Flyway basics", FLYWAY);
        addDocument(token, kb, "Pizza", PIZZA);
        var conversation = startConversation(kb);

        mvc.perform(as(token, post("/api/conversations/" + conversation + "/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\": \"How does Flyway name and record versioned migrations?\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources[0].documentId").value(Long.parseLong(flywayDoc)))
                .andExpect(jsonPath("$.sources[0].title").value("Flyway basics"));

        var systemPrompt = model.lastMessages().getFirst().getText();
        assertThat(systemPrompt).contains("[1] Flyway basics").contains("schema history table");
        assertThat(systemPrompt).doesNotContain("Neapolitan");
    }

    @Test
    void neverRetrievesFromAnotherUsersKnowledgeBase() throws Exception {
        var other = registerUser(mvc);
        var theirs = createKnowledgeBase(other, "theirs");
        addDocument(other, theirs, "Flyway basics", FLYWAY);

        var mine = createKnowledgeBase(token, "mine");
        addDocument(token, mine, "Pizza", PIZZA);
        var conversation = startConversation(mine);

        mvc.perform(as(token, post("/api/conversations/" + conversation + "/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\": \"How does Flyway name versioned migrations?\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources").isEmpty());

        assertThat(model.lastMessages().getFirst().getText()).doesNotContain("schema history");
    }

    @Test
    void deletingADocumentRemovesItsChunks() throws Exception {
        var kb = createKnowledgeBase(token, "temp");
        var doc = addDocument(token, kb, "Flyway basics", FLYWAY);
        assertThat(chunksFor(doc)).isPositive();

        mvc.perform(as(token, delete("/api/knowledge-bases/" + kb + "/documents/" + doc))).andExpect(status().isNoContent());

        assertThat(chunksFor(doc)).isZero();
    }

    @Test
    void reindexRebuildsTheChunksOfOneKnowledgeBase() throws Exception {
        var kb = createKnowledgeBase(token, "reindex me");
        var doc = addDocument(token, kb, "Flyway basics", FLYWAY);
        jdbc.update("delete from vector_store");

        mvc.perform(as(token, post("/api/knowledge-bases/" + kb + "/reindex")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documents").value(1));

        assertThat(chunksFor(doc)).isPositive();
    }

    private int chunksFor(String documentId) {
        return jdbc.queryForObject("select count(*) from vector_store where (metadata ->> 'documentId')::bigint = ?",
                Integer.class, Long.parseLong(documentId));
    }

    private String createKnowledgeBase(String user, String name) throws Exception {
        var location = mvc.perform(as(user, post("/api/knowledge-bases")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"" + name + "\"}")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        return location.substring(location.lastIndexOf('/') + 1);
    }

    private String addDocument(String user, String kb, String title, String content) throws Exception {
        var json = mvc.perform(as(user, post("/api/knowledge-bases/" + kb + "/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"" + title + "\", \"content\": \"" + content.replace("\n", " ") + "\"}")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.replaceAll("^\\{\"id\":(\\d+).*", "$1");
    }

    private String startConversation(String kb) throws Exception {
        var json = mvc.perform(as(token, post("/api/conversations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"rag\", \"knowledgeBaseId\": " + kb + "}")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.replaceAll("^\\{\"id\":(\\d+).*", "$1");
    }
}
