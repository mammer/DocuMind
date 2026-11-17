package com.mammer.maambot.auth;

import com.mammer.maambot.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthApiTest {

    @Autowired
    MockMvc mvc;

    @Test
    void registersLogsInAndUsesTheToken() throws Exception {
        register("ada@example.com", "analytical engine").andExpect(status().isCreated());

        var body = login("ADA@example.com", "analytical engine")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString();
        var token = body.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");

        mvc.perform(get("/api/knowledge-bases").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsADuplicateEmail() throws Exception {
        register("grace@example.com", "compilers are fun").andExpect(status().isCreated());
        register("Grace@Example.com", "compilers are fun").andExpect(status().isConflict());
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
        register("alan@example.com", "the imitation game").andExpect(status().isCreated());

        var wrongPassword = login("alan@example.com", "not the password").andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        var unknownEmail = login("nobody@example.com", "not the password").andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(wrongPassword.replaceAll("\"instance\":\"[^\"]*\"", ""))
                .isEqualTo(unknownEmail.replaceAll("\"instance\":\"[^\"]*\"", ""));
    }

    @Test
    void rejectsATamperedToken() throws Exception {
        mvc.perform(get("/api/knowledge-bases").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void enforcesAMinimumPasswordLength() throws Exception {
        register("short@example.com", "123").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    private org.springframework.test.web.servlet.ResultActions register(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"" + email + "\", \"password\": \"" + password + "\"}"));
    }

    private org.springframework.test.web.servlet.ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"" + email + "\", \"password\": \"" + password + "\"}"));
    }
}
