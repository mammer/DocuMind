package com.mammer.maambot;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Full application against Postgres in Testcontainers, with a fake model instead of Ollama. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {"spring.ai.model.chat=none", "spring.ai.model.embedding=none"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, IntegrationTest.FakeAi.class})
public @interface IntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    class FakeAi {

        @Bean
        FakeChatModel fakeChatModel() {
            return new FakeChatModel();
        }
    }
}
