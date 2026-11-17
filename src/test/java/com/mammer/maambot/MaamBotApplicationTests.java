package com.mammer.maambot;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MaamBotApplicationTests {

    @Test
    void contextLoadsAndFlywayMigrationsMatchTheEntities() {
    }
}
