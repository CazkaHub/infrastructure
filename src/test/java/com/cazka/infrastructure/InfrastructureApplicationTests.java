package com.cazka.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.config.environment.Environment;
import org.springframework.cloud.config.environment.PropertySource;
import org.springframework.cloud.config.server.environment.EnvironmentRepository;

@SpringBootTest(properties = {"spring.profiles.active=native"})
class InfrastructureApplicationTests {

    @Autowired private EnvironmentRepository environmentRepository;

    @Test
    void contextLoads() {
        assertThat(environmentRepository).isNotNull();
    }

    @Test
    void shouldLoadSelectedProfiles() {
        Environment env =
                environmentRepository.findOne(
                        "device-registry-service",
                        "postgres,aws-iot,jwt,observability",
                        "main");

        assertThat(env).isNotNull();
        Map<String, Object> mergedProps = flattenPropertySources(env.getPropertySources());

        assertThat(String.valueOf(mergedProps.get("spring.datasource.hikari.maximum-pool-size")))
                .isEqualTo("15");
        assertThat(String.valueOf(mergedProps.get("spring.jpa.hibernate.ddl-auto")))
                .isEqualTo("validate");
        assertThat(String.valueOf(mergedProps.get("aws.iot.mqtt-port"))).isEqualTo("8883");
        assertThat(String.valueOf(mergedProps.get("cazka.security.jwt.algorithm")))
                .isEqualTo("RS256");
    }

    private Map<String, Object> flattenPropertySources(Collection<PropertySource> sources) {
        return sources.stream()
                .flatMap(ps -> ps.getSource().entrySet().stream())
                .collect(
                        Collectors.toMap(
                                e -> String.valueOf(e.getKey()),
                                Map.Entry::getValue,
                                (higherPrecedence, lowerPrecedence) -> higherPrecedence));
    }
}
