package com.cazka.infrastructure.observability;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

class LogbackJsonToggleTest {

    @Nested
    @SpringBootTest(
            properties = {
                "spring.profiles.active=native",
                "cazka.logging.json.enabled=true",
                "management.otlp.metrics.export.enabled=false"
            })
    @DirtiesContext
    class WhenJsonLoggingEnabled {

        @Test
        void shouldAttachJsonConsoleAppender() {
            LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
            Logger root = context.getLogger(Logger.ROOT_LOGGER_NAME);
            assertThat(root.getAppender("JSON_CONSOLE")).isNotNull();
            assertThat(root.getAppender("CONSOLE")).isNull();
        }
    }

    @Nested
    @SpringBootTest(
            properties = {
                "spring.profiles.active=native",
                "cazka.logging.json.enabled=false",
                "management.otlp.metrics.export.enabled=false"
            })
    @DirtiesContext
    class WhenJsonLoggingDisabled {

        @Test
        void shouldAttachPlainConsoleAppender() {
            LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
            Logger root = context.getLogger(Logger.ROOT_LOGGER_NAME);
            assertThat(root.getAppender("CONSOLE")).isNotNull();
            assertThat(root.getAppender("JSON_CONSOLE")).isNull();
        }
    }
}
