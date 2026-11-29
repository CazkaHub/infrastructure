package com.cazka.infrastructure.config;

import com.cazka.infrastructure.observability.ConfigServerMetrics;
import io.micrometer.observation.ObservationRegistry;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.config.environment.Environment;
import org.springframework.cloud.config.environment.PropertySource;
import org.springframework.cloud.config.environment.PropertyValueDescriptor;
import org.springframework.cloud.config.server.config.ConfigServerProperties;
import org.springframework.cloud.config.server.environment.EnvironmentRepository;
import org.springframework.cloud.config.server.environment.SearchPathCompositeEnvironmentRepository;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.util.PropertyPlaceholderHelper;

/**
 * Primary {@link EnvironmentRepository} that resolves {@code ${...}} placeholders across all
 * composite backends (such as AWS Secrets Manager and Git/native YAML) on the server before
 * returning the {@link Environment} to client microservices.
 *
 * <p>Because this bean extends {@link SearchPathCompositeEnvironmentRepository}, Spring Cloud
 * Config's default {@code CompositeConfiguration} backs off automatically while preserving backend
 * ordering, search-path resource resolution, and Micrometer observations. No extra configuration or
 * secret keys are required.
 */
@Component
@Primary
public class PlaceholderResolvingEnvironmentRepository
        extends SearchPathCompositeEnvironmentRepository {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(PlaceholderResolvingEnvironmentRepository.class);

    // valueSeparator is null so unresolved placeholders keep their "${key:default}" syntax
    // intact for client-side defaults or local environment overrides.
    private static final PropertyPlaceholderHelper PLACEHOLDER_HELPER =
            new PropertyPlaceholderHelper("${", "}", null, null, true);

    private final ConfigServerMetrics metrics;

    public PlaceholderResolvingEnvironmentRepository(
            @Autowired(required = false) List<EnvironmentRepository> environmentRepositories,
            ConfigServerProperties configServerProperties,
            ObjectProvider<ObservationRegistry> observationRegistry,
            ConfigServerMetrics metrics) {
        super(
                environmentRepositories != null ? environmentRepositories : List.of(),
                observationRegistry.getIfAvailable(() -> ObservationRegistry.NOOP),
                configServerProperties.isFailOnCompositeError());
        this.metrics = metrics;
    }

    @Override
    public Environment findOne(
            String application, String profile, String label, boolean includeOrigin) {
        long startNanos = System.nanoTime();
        try {
            Environment raw = super.findOne(application, profile, label, includeOrigin);
            Resolution resolution = resolvePlaceholders(raw);
            Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);

            metrics.recordResolution(
                    application,
                    duration,
                    resolution.resolvedCount(),
                    resolution.deferredCount());

            LOGGER.info(
                    "Served configuration application={} profiles={} label={} propertySources={} resolvedPlaceholders={} deferredPlaceholders={} durationMs={}",
                    application,
                    profile,
                    label,
                    raw.getPropertySources().size(),
                    resolution.resolvedCount(),
                    resolution.deferredCount(),
                    duration.toMillis());
            return resolution.environment();
        } catch (RuntimeException ex) {
            Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
            metrics.recordResolutionFailure(application, duration);
            LOGGER.error(
                    "Failed to serve configuration application={} profiles={} label={} durationMs={}",
                    application,
                    profile,
                    label,
                    duration.toMillis(),
                    ex);
            throw ex;
        }
    }

    static Resolution resolvePlaceholders(Environment environment) {
        Map<String, Object> lookup = collectProperties(environment);
        if (lookup.isEmpty()) {
            return new Resolution(environment, 0, 0);
        }

        int[] counters = new int[2]; // [0] = resolved, [1] = deferred
        Environment resolved = new Environment(environment);

        for (PropertySource source : environment.getPropertySources()) {
            Map<Object, Object> updated = new LinkedHashMap<>();
            boolean changed = false;

            for (Map.Entry<?, ?> entry : source.getSource().entrySet()) {
                String currentKey = entry.getKey() != null ? String.valueOf(entry.getKey()) : null;
                Object original = entry.getValue();
                Object value = resolveValue(original, currentKey, lookup, counters);
                changed |= value != original;
                updated.put(entry.getKey(), value);
            }

            resolved.add(changed ? new PropertySource(source.getName(), updated) : source);
        }
        return new Resolution(resolved, counters[0], counters[1]);
    }

    private static Map<String, Object> collectProperties(Environment environment) {
        Map<String, Object> properties = new LinkedHashMap<>();
        // Property sources are ordered highest-to-lowest precedence (e.g., AWS Secrets Manager
        // order=1 before Git/native order=2), so the first concrete value wins.
        for (PropertySource source : environment.getPropertySources()) {
            flatten("", source.getSource(), properties);
        }
        return properties;
    }

    private static void flatten(String prefix, Map<?, ?> source, Map<String, Object> target) {
        source.forEach(
                (rawKey, rawValue) -> {
                    if (rawKey == null) {
                        return;
                    }
                    Object unwrapped = unwrap(rawValue);
                    if (unwrapped == null) {
                        return;
                    }
                    String key = prefix.isEmpty() ? String.valueOf(rawKey) : prefix + "." + rawKey;
                    if (unwrapped instanceof Map<?, ?> nested) {
                        flatten(key, nested, target);
                    } else if (!isSelfReferencingPlaceholder(key, unwrapped)) {
                        target.putIfAbsent(key, unwrapped);
                    }
                });
    }

    private static Object resolveValue(
            Object value, String currentKey, Map<String, Object> lookup, int[] counters) {
        if (value instanceof String text) {
            String resolved = resolveString(text, currentKey, lookup, counters);
            return resolved.equals(text) ? value : resolved;
        }
        if (value instanceof PropertyValueDescriptor descriptor
                && descriptor.getValue() instanceof String text) {
            String resolved = resolveString(text, currentKey, lookup, counters);
            return resolved.equals(text)
                    ? value
                    : new PropertyValueDescriptor(resolved, descriptor.getOrigin());
        }
        return value;
    }

    private static String resolveString(
            String text, String currentKey, Map<String, Object> lookup, int[] counters) {
        if (!text.contains("${")) {
            return text;
        }
        return PLACEHOLDER_HELPER.replacePlaceholders(
                text,
                placeholder -> {
                    int separator = placeholder.indexOf(':');
                    String key =
                            (separator < 0 ? placeholder : placeholder.substring(0, separator))
                                    .strip();
                    Object replacement = lookup.get(key);
                    if (replacement != null
                            && !(key.equals(currentKey) && String.valueOf(replacement).equals(text))) {
                        counters[0]++;
                        return String.valueOf(replacement);
                    }
                    counters[1]++;
                    return null;
                });
    }

    private static boolean isSelfReferencingPlaceholder(String key, Object value) {
        if (!(value instanceof String text)) {
            return false;
        }
        String trimmed = text.strip();
        return trimmed.startsWith("${" + key + ":") || trimmed.equals("${" + key + "}");
    }

    private static Object unwrap(Object value) {
        return value instanceof PropertyValueDescriptor descriptor ? descriptor.getValue() : value;
    }

    record Resolution(Environment environment, int resolvedCount, int deferredCount) {}
}
