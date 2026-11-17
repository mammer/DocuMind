package com.mammer.maambot.knowledge;

import com.mammer.maambot.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.mammer.maambot.ApiTestSupport.as;
import static com.mammer.maambot.ApiTestSupport.registerUser;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class KnowledgeApiTest {

    @Autowired
    MockMvc mvc;

    String token;

    @BeforeEach
    void signIn() throws Exception {
        token = registerUser(mvc);
    }

    @Test
    void createsAKnowledgeBaseAndAddsADocument() throws Exception {
        var location = mvc.perform(as(token, post("/api/knowledge-bases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Spring notes", "description": "Things I keep forgetting"}
                                """)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/knowledge-bases/")))
                .andExpect(jsonPath("$.name").value("Spring notes"))
                .andReturn().getResponse().getHeader("Location");

        mvc.perform(as(token, post(location + "/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Transactions", "content": "readOnly = true lets Hibernate skip dirty checking."}
                                """)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Transactions"));

        mvc.perform(as(token, get(location + "/documents")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Transactions"));
    }

    @Test
    void rejectsInvalidInputWithFieldErrors() throws Exception {
        mvc.perform(as(token, post("/api/knowledge-bases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "  "}
                                """)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.name").exists());
    }

    @Test
    void returnsProblemDetailForUnknownIds() throws Exception {
        mvc.perform(as(token, get("/api/knowledge-bases/999999")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Knowledge base 999999 not found"));
    }

    @Test
    void doesNotServeADocumentThroughAnotherKnowledgeBase() throws Exception {
        var first = createKnowledgeBase("first");
        var second = createKnowledgeBase("second");
        var documentUrl = mvc.perform(as(token, post(first + "/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "private", "content": "only in the first one"}
                                """)))
                .andReturn().getResponse().getContentAsString();
        var documentId = documentUrl.replaceAll(".*\"id\":(\\d+).*", "$1");

        mvc.perform(as(token, get(second + "/documents/" + documentId))).andExpect(status().isNotFound());
        mvc.perform(as(token, delete(second + "/documents/" + documentId))).andExpect(status().isNotFound());
        mvc.perform(as(token, get(first + "/documents/" + documentId))).andExpect(status().isOk());
    }

    @Test
    void requiresAToken() throws Exception {
        mvc.perform(get("/api/knowledge-bases")).andExpect(status().isUnauthorized());
    }

    @Test
    void hidesOtherUsersKnowledgeBases() throws Exception {
        var mine = createKnowledgeBase("mine");
        var someoneElse = registerUser(mvc);

        mvc.perform(as(someoneElse, get(mine))).andExpect(status().isNotFound());
        mvc.perform(as(someoneElse, get(mine + "/documents"))).andExpect(status().isNotFound());
        mvc.perform(as(someoneElse, get("/api/knowledge-bases")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void publishesAnOpenApiDescription() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/knowledge-bases']").exists());
    }

    private String createKnowledgeBase(String name) throws Exception {
        return mvc.perform(as(token, post("/api/knowledge-bases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"" + name + "\"}")))
                .andReturn().getResponse().getHeader("Location");
    }
}
