package com.cazka.infrastructure.observability;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.core.ConsoleAppender;
import java.nio.charset.StandardCharsets;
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
        void shouldAttachJsonConsoleAppenderWithUtcPlus7Timestamps() {
            LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
            Logger root = context.getLogger(Logger.ROOT_LOGGER_NAME);
            assertThat(root.getAppender("JSON_CONSOLE")).isNotNull();
            assertThat(root.getAppender("CONSOLE")).isNull();

            @SuppressWarnings("unchecked")
            ConsoleAppender<ILoggingEvent> appender =
                    (ConsoleAppender<ILoggingEvent>) root.getAppender("JSON_CONSOLE");
            LoggingEvent event =
                    new LoggingEvent(
                            Logger.FQCN, root, Level.INFO, "timestamp check", null, null);
            String encoded = new String(appender.getEncoder().encode(event), StandardCharsets.UTF_8);
            assertThat(encoded).contains("+07:00");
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
        void shouldAttachPlainConsoleAppenderWithUtcPlus7Timestamps() {
            LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
            Logger root = context.getLogger(Logger.ROOT_LOGGER_NAME);
            assertThat(root.getAppender("CONSOLE")).isNotNull();
            assertThat(root.getAppender("JSON_CONSOLE")).isNull();

            @SuppressWarnings("unchecked")
            ConsoleAppender<ILoggingEvent> appender =
                    (ConsoleAppender<ILoggingEvent>) root.getAppender("CONSOLE");
            LoggingEvent event =
                    new LoggingEvent(
                            Logger.FQCN, root, Level.INFO, "timestamp check", null, null);
            String encoded = new String(appender.getEncoder().encode(event), StandardCharsets.UTF_8);
            assertThat(encoded).contains("+07:00");
        }
    }
}
