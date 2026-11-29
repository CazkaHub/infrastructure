package com.cazka.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.cazka.infrastructure.observability.ConfigServerMetrics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.config.environment.Environment;
import org.springframework.cloud.config.environment.PropertySource;
import org.springframework.cloud.config.server.environment.EnvironmentRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.profiles.active=native",
            "cazka.logging.json.enabled=false",
            "management.otlp.metrics.export.enabled=false"
        })
class SecretInjectionIntegrationTest {

    @LocalServerPort private int port;

    @Autowired private MeterRegistry meterRegistry;

    private final RestTemplate restTemplate = new RestTemplate();

    @TestConfiguration
    static class StubSecretsRepositoryConfig {

        @Bean
        EnvironmentRepository stubAwsSecretsRepository() {
            return new StubAwsSecretsRepository();
        }
    }

    static final class StubAwsSecretsRepository implements EnvironmentRepository, Ordered {

        @Override
        public Environment findOne(String application, String profile, String label) {
            Environment env = new Environment(application, profile.split(","));
            env.add(
                    new PropertySource(
                            "aws:secrets:/cazka/development/application/",
                            Map.of(
                                    "cazka.postgres.host", "cazka-pg18.ap-southeast-1.rds.amazonaws.com",
                                    "cazka.postgres.port", "5432",
                                    "cazka.postgres.database", "cazka_dev",
                                    "cazka.postgres.username", "cazka_user",
                                    "cazka.postgres.password", "top-secret-password",
                                    "cazka.aws.iot.endpoint", "abc123-ats.iot.ap-southeast-1.amazonaws.com",
                                    "cazka.jwt.public-key", "PEM-PUBLIC-KEY",
                                    "cazka.environment", "staging")));
            return env;
        }

        @Override
        public int getOrder() {
            return 1;
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldInjectSecretsIntoV1AndV2ResponsesAndRecordMetrics() {
        String url =
                "http://localhost:"
                        + port
                        + "/device-registry-service/postgres,aws-iot,jwt,observability";

        // 1. Standard application/json request
        ResponseEntity<Map> v1Response = restTemplate.getForEntity(url, Map.class);
        assertThat(v1Response.getStatusCode().is2xxSuccessful()).isTrue();
        Map<String, Object> v1Postgres = findSourceBySuffix(v1Response.getBody(), "application-postgres.yml");
        assertThat(v1Postgres.get("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://cazka-pg18.ap-southeast-1.rds.amazonaws.com:5432/cazka_dev");
        assertThat(v1Postgres.get("spring.datasource.username")).isEqualTo("cazka_user");
        assertThat(v1Postgres.get("spring.datasource.password")).isEqualTo("top-secret-password");

        Map<String, Object> v1Observability =
                findSourceBySuffix(v1Response.getBody(), "application-observability.yml");
        assertThat(v1Observability.get("cazka.environment")).isEqualTo("staging");
        assertThat(v1Observability.get("cazka.observability.aws.cloudwatch.log-group-prefix"))
                .isEqualTo("/cazka/staging");

        // 2. Origin-tracked v2+json request (default used by Spring Cloud Config Client)
        HttpHeaders v2Headers = new HttpHeaders();
        v2Headers.setAccept(
                List.of(MediaType.parseMediaType("application/vnd.spring-cloud.config-server.v2+json")));
        ResponseEntity<Map> v2Response =
                restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(v2Headers), Map.class);
        assertThat(v2Response.getStatusCode().is2xxSuccessful()).isTrue();

        Map<String, Object> v2Postgres = findSourceBySuffix(v2Response.getBody(), "application-postgres.yml");
        Map<String, Object> urlDescriptor = (Map<String, Object>) v2Postgres.get("spring.datasource.url");
        assertThat(urlDescriptor.get("value"))
                .isEqualTo("jdbc:postgresql://cazka-pg18.ap-southeast-1.rds.amazonaws.com:5432/cazka_dev");
        assertThat(urlDescriptor.get("origin")).isNotNull();

        Map<String, Object> v2AwsIot = findSourceBySuffix(v2Response.getBody(), "application-aws-iot.yml");
        Map<String, Object> brokerDescriptor = (Map<String, Object>) v2AwsIot.get("aws.iot.broker-endpoint");
        assertThat(brokerDescriptor.get("value"))
                .isEqualTo("abc123-ats.iot.ap-southeast-1.amazonaws.com");

        // 3. Verify custom Micrometer metrics recorded for the client hits
        Timer requestTimer =
                meterRegistry
                        .find(ConfigServerMetrics.REQUEST_TIMER)
                        .tag(ConfigServerMetrics.TAG_APPLICATION, "device-registry-service")
                        .tag(ConfigServerMetrics.TAG_STATUS, "200")
                        .tag(ConfigServerMetrics.TAG_OUTCOME, "success")
                        .timer();
        assertThat(requestTimer).isNotNull();
        assertThat(requestTimer.count()).isGreaterThanOrEqualTo(2L);

        Counter resolvedCounter =
                meterRegistry
                        .find(ConfigServerMetrics.RESOLVED_COUNTER)
                        .tag(ConfigServerMetrics.TAG_APPLICATION, "device-registry-service")
                        .counter();
        assertThat(resolvedCounter).isNotNull();
        assertThat(resolvedCounter.count()).isGreaterThan(0.0);

        // 4. Verify actuator probes do not pollute config request metrics
        ResponseEntity<String> health =
                restTemplate.getForEntity("http://localhost:" + port + "/actuator/health", String.class);
        assertThat(health.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(
                        meterRegistry
                                .find(ConfigServerMetrics.REQUEST_TIMER)
                                .tag(ConfigServerMetrics.TAG_APPLICATION, "actuator")
                                .timer())
                .isNull();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> findSourceBySuffix(Map<String, Object> body, String suffix) {
        List<Map<String, Object>> sources = (List<Map<String, Object>>) body.get("propertySources");
        return sources.stream()
                .filter(ps -> String.valueOf(ps.get("name")).endsWith(suffix))
                .map(ps -> (Map<String, Object>) ps.get("source"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Property source not found: " + suffix));
    }
}
