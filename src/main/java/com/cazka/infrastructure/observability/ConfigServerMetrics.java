package com.cazka.infrastructure.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Custom Micrometer meters tracking client configuration hits and server-side placeholder
 * resolution.
 *
 * <ul>
 *   <li>{@value #REQUEST_TIMER} – count and latency of incoming configuration requests from client
 *       microservices, tagged with {@code application}, {@code method}, {@code status}, and {@code
 *       outcome}.
 *   <li>{@value #RESOLUTION_TIMER} – time spent assembling backend repositories and resolving
 *       placeholders, tagged with {@code application} and {@code outcome}.
 *   <li>{@value #RESOLVED_COUNTER} – placeholders resolved on the server (e.g., injected from AWS
 *       Secrets Manager).
 *   <li>{@value #DEFERRED_COUNTER} – placeholders left for client-side defaults or local overrides.
 * </ul>
 */
@Component
public class ConfigServerMetrics {

    public static final String METRIC_PREFIX = "cazka.config";
    public static final String REQUEST_TIMER = METRIC_PREFIX + ".requests";
    public static final String RESOLUTION_TIMER = METRIC_PREFIX + ".environment.resolution";
    public static final String RESOLVED_COUNTER = METRIC_PREFIX + ".placeholders.resolved";
    public static final String DEFERRED_COUNTER = METRIC_PREFIX + ".placeholders.deferred";

    public static final String TAG_APPLICATION = "application";
    public static final String TAG_METHOD = "method";
    public static final String TAG_STATUS = "status";
    public static final String TAG_OUTCOME = "outcome";

    private static final String UNKNOWN_APPLICATION = "unknown";

    private final MeterRegistry registry;

    public ConfigServerMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordHttpRequest(
            String application, String method, int status, String outcome, Duration duration) {
        Timer.builder(REQUEST_TIMER)
                .description("Incoming configuration requests from client microservices")
                .tag(TAG_APPLICATION, applicationTag(application))
                .tag(TAG_METHOD, StringUtils.hasText(method) ? method : "UNKNOWN")
                .tag(TAG_STATUS, String.valueOf(status))
                .tag(TAG_OUTCOME, outcome)
                .register(registry)
                .record(duration);
    }

    public void recordResolution(
            String application, Duration duration, int resolvedPlaceholders, int deferredPlaceholders) {
        String app = applicationTag(application);
        resolutionTimer(app, "success").record(duration);
        counter(RESOLVED_COUNTER, "Placeholders resolved on the server", app)
                .increment(resolvedPlaceholders);
        counter(DEFERRED_COUNTER, "Placeholders left for client-side resolution", app)
                .increment(deferredPlaceholders);
    }

    public void recordResolutionFailure(String application, Duration duration) {
        resolutionTimer(applicationTag(application), "failure").record(duration);
    }

    private Timer resolutionTimer(String application, String outcome) {
        return Timer.builder(RESOLUTION_TIMER)
                .description("Time taken to assemble and resolve a client environment")
                .tag(TAG_APPLICATION, application)
                .tag(TAG_OUTCOME, outcome)
                .register(registry);
    }

    private Counter counter(String name, String description, String application) {
        return Counter.builder(name)
                .description(description)
                .tag(TAG_APPLICATION, application)
                .register(registry);
    }

    private static String applicationTag(String application) {
        return StringUtils.hasText(application) ? application : UNKNOWN_APPLICATION;
    }
}
