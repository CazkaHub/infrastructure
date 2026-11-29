package com.cazka.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.config.environment.Environment;
import org.springframework.cloud.config.environment.PropertySource;
import org.springframework.cloud.config.environment.PropertyValueDescriptor;

class PlaceholderResolvingEnvironmentRepositoryTest {

    @Test
    void shouldInjectSecretValuesIntoPlaceholders() {
        Environment environment = new Environment("device-registry-service", "postgres");
        environment.add(
                new PropertySource(
                        "aws:secrets:/cazka/development/application/",
                        Map.of(
                                "cazka.postgres.host", "cazka-pg18.rds.amazonaws.com",
                                "cazka.postgres.port", "5432",
                                "cazka.postgres.database", "cazka_prod",
                                "cazka.postgres.username", "cazka_user",
                                "cazka.postgres.password", "super-secret")));
        environment.add(
                new PropertySource(
                        "file:./config/application-postgres.yml",
                        Map.of(
                                "spring.datasource.url",
                                "jdbc:postgresql://${cazka.postgres.host:localhost}:${cazka.postgres.port:5432}/${cazka.postgres.database:cazka}",
                                "spring.datasource.username",
                                "${cazka.postgres.username:postgres}",
                                "spring.datasource.password",
                                "${cazka.postgres.password:postgres}")));

        PlaceholderResolvingEnvironmentRepository.Resolution result =
                PlaceholderResolvingEnvironmentRepository.resolvePlaceholders(environment);

        assertThat(result.resolvedCount()).isEqualTo(5);
        assertThat(result.deferredCount()).isZero();

        Map<?, ?> postgresSource = result.environment().getPropertySources().get(1).getSource();
        assertThat(postgresSource.get("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://cazka-pg18.rds.amazonaws.com:5432/cazka_prod");
        assertThat(postgresSource.get("spring.datasource.username")).isEqualTo("cazka_user");
        assertThat(postgresSource.get("spring.datasource.password")).isEqualTo("super-secret");
    }

    @Test
    void shouldResolveOriginTrackedDescriptorsAndKeepUnresolvedDefaultsIntact() {
        Environment environment = new Environment("device-registry-service", "postgres");
        environment.add(
                new PropertySource(
                        "aws:secrets:/cazka/development/application/",
                        Map.of("cazka.postgres.host", "db.internal")));
        environment.add(
                new PropertySource(
                        "file:./config/application-postgres.yml",
                        Map.of(
                                "spring.datasource.url",
                                new PropertyValueDescriptor(
                                        "jdbc:postgresql://${cazka.postgres.host:localhost}:${cazka.postgres.port:5432}/cazka",
                                        "14:10"))));

        PlaceholderResolvingEnvironmentRepository.Resolution result =
                PlaceholderResolvingEnvironmentRepository.resolvePlaceholders(environment);

        Object resolved =
                result.environment()
                        .getPropertySources()
                        .get(1)
                        .getSource()
                        .get("spring.datasource.url");
        assertThat(resolved).isInstanceOf(PropertyValueDescriptor.class);
        PropertyValueDescriptor descriptor = (PropertyValueDescriptor) resolved;
        assertThat(descriptor.getValue())
                .isEqualTo("jdbc:postgresql://db.internal:${cazka.postgres.port:5432}/cazka");
        assertThat(descriptor.getOrigin()).isEqualTo("14:10");
        assertThat(result.resolvedCount()).isEqualTo(1);
        assertThat(result.deferredCount()).isEqualTo(1);
    }

    @Test
    void shouldFlattenNestedSecretsAndRespectPrecedenceWithoutSelfCycle() {
        Environment environment = new Environment("auth-service", "jwt,observability");
        environment.add(
                new PropertySource(
                        "aws:secrets:/cazka/development/auth-service/",
                        Map.of("cazka.jwt.issuer", "service-specific-issuer")));
        environment.add(
                new PropertySource(
                        "aws:secrets:/cazka/development/application/",
                        Map.of(
                                "cazka",
                                Map.of(
                                        "jwt",
                                        Map.of(
                                                "issuer", "shared-issuer",
                                                "public-key", "PEM-PUBLIC-KEY")))));
        environment.add(
                new PropertySource(
                        "file:./config/application-jwt.yml",
                        Map.of(
                                "cazka.security.jwt.issuer", "${cazka.jwt.issuer:default-issuer}",
                                "cazka.security.jwt.public-key", "${cazka.jwt.public-key:local}",
                                "cazka.environment", "${cazka.environment:development}")));

        PlaceholderResolvingEnvironmentRepository.Resolution result =
                PlaceholderResolvingEnvironmentRepository.resolvePlaceholders(environment);
        Map<?, ?> yamlSource = result.environment().getPropertySources().get(2).getSource();

        assertThat(yamlSource.get("cazka.security.jwt.issuer"))
                .isEqualTo("service-specific-issuer");
        assertThat(yamlSource.get("cazka.security.jwt.public-key")).isEqualTo("PEM-PUBLIC-KEY");
        assertThat(yamlSource.get("cazka.environment"))
                .isEqualTo("${cazka.environment:development}");
    }
}
