package com.cazka.infrastructure.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Logs every incoming configuration request from client microservices and records request-level
 * Micrometer metrics via {@link ConfigServerMetrics}.
 *
 * <p>Actuator endpoints ({@code /actuator/**}) are excluded so container health probes do not
 * pollute configuration access logs or request metrics. Request and response payloads as well as
 * credentials are never logged.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ConfigRequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConfigRequestLoggingFilter.class);

    private static final String HEADER_REQUEST_ID = "X-Request-Id";
    private static final String HEADER_FORWARDED_FOR = "X-Forwarded-For";
    private static final String OPERATION_CONFIG_FETCH = "config.fetch";

    @Autowired private ConfigServerMetrics metrics;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path != null && (path.startsWith("/actuator") || path.equals("/error"));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        long startNanos = System.nanoTime();
        String requestId = resolveRequestId(request);
        String clientIp = resolveClientIp(request);
        String method = request.getMethod();
        String path = request.getRequestURI();
        String application = extractApplication(path);

        MDC.put("requestId", requestId);
        response.setHeader(HEADER_REQUEST_ID, requestId);
        MDC.put("operation", OPERATION_CONFIG_FETCH);
        MDC.put("clientApp", application);
        MDC.put("clientIp", clientIp);
        MDC.put("httpMethod", method);
        MDC.put("httpPath", path);

        Throwable failure = null;
        try {
            filterChain.doFilter(request, response);
        } catch (Throwable ex) {
            failure = ex;
            throw ex;
        } finally {
            Duration duration = Duration.ofNanos(System.nanoTime() - startNanos);
            int status = failure != null ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus();
            String outcome = classifyOutcome(status, failure);

            MDC.put("httpStatus", String.valueOf(status));
            MDC.put("durationMs", String.valueOf(duration.toMillis()));
            MDC.put("outcome", outcome);

            metrics.recordHttpRequest(application, method, status, outcome, duration);
            logAccess(method, path, application, clientIp, status, outcome, duration, failure);

            MDC.remove("requestId");
            MDC.remove("operation");
            MDC.remove("clientApp");
            MDC.remove("clientIp");
            MDC.remove("httpMethod");
            MDC.remove("httpPath");
            MDC.remove("httpStatus");
            MDC.remove("durationMs");
            MDC.remove("outcome");
        }
    }

    private static void logAccess(
            String method,
            String path,
            String application,
            String clientIp,
            int status,
            String outcome,
            Duration duration,
            Throwable failure) {
        if (failure != null || status >= 500) {
            LOGGER.error(
                    "Config request completed method={} path={} application={} clientIp={} status={} outcome={} durationMs={}",
                    method,
                    path,
                    application,
                    clientIp,
                    status,
                    outcome,
                    duration.toMillis(),
                    failure);
        } else if (status >= 400) {
            LOGGER.warn(
                    "Config request completed method={} path={} application={} clientIp={} status={} outcome={} durationMs={}",
                    method,
                    path,
                    application,
                    clientIp,
                    status,
                    outcome,
                    duration.toMillis());
        } else {
            LOGGER.info(
                    "Config request completed method={} path={} application={} clientIp={} status={} outcome={} durationMs={}",
                    method,
                    path,
                    application,
                    clientIp,
                    status,
                    outcome,
                    duration.toMillis());
        }
    }

    private static String resolveRequestId(HttpServletRequest request) {
        String header = request.getHeader(HEADER_REQUEST_ID);
        return StringUtils.hasText(header) ? header.strip() : UUID.randomUUID().toString();
    }

    private static String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader(HEADER_FORWARDED_FOR);
        if (StringUtils.hasText(forwarded)) {
            int comma = forwarded.indexOf(',');
            return (comma >= 0 ? forwarded.substring(0, comma) : forwarded).strip();
        }
        return request.getRemoteAddr();
    }

    /**
     * Extracts the target application name from standard Spring Cloud Config Server request paths
     * such as {@code /{application}/{profile}[/{label}]} or {@code /{application}-{profile}.yml}.
     */
    static String extractApplication(String path) {
        if (!StringUtils.hasText(path)) {
            return "unknown";
        }
        String trimmed = path.startsWith("/") ? path.substring(1) : path;
        if (trimmed.isEmpty()) {
            return "unknown";
        }
        String[] segments = trimmed.split("/");
        if (segments.length == 1) {
            String segment = stripExtension(segments[0]);
            int separator = segment.lastIndexOf('-');
            return separator > 0 ? segment.substring(0, separator) : segment;
        }
        if (segments.length == 2 && hasConfigExtension(segments[1])) {
            String segment = stripExtension(segments[1]);
            int separator = segment.lastIndexOf('-');
            return separator > 0 ? segment.substring(0, separator) : segment;
        }
        return segments[0];
    }

    private static boolean hasConfigExtension(String segment) {
        return segment.endsWith(".yml")
                || segment.endsWith(".yaml")
                || segment.endsWith(".properties")
                || segment.endsWith(".json");
    }

    private static String stripExtension(String segment) {
        int dot = segment.lastIndexOf('.');
        return dot > 0 ? segment.substring(0, dot) : segment;
    }

    private static String classifyOutcome(int status, Throwable failure) {
        if (failure != null || status >= 500) {
            return "server_error";
        }
        if (status >= 400) {
            return "client_error";
        }
        return "success";
    }
}
