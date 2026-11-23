# ==============================================================================
# Stage 1: Build & Extract Spring Boot Layered JAR
# ==============================================================================
FROM eclipse-temurin:25-jdk-alpine AS builder

WORKDIR /workspace

# Copy Maven Wrapper & pom.xml terlebih dahulu untuk mengoptimalkan Docker layer cache
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

# Copy source code dan config, lalu build artifact
COPY src/ src/
COPY config/ config/
RUN ./mvnw package -DskipTests -B && \
    java -Djarmode=tools -jar target/*.jar extract --layers --launcher --destination extracted

# ==============================================================================
# Stage 2: Minimal Runtime Container (Alpine JRE 25 + Non-Root User)
# ==============================================================================
FROM eclipse-temurin:25-jre-alpine AS runtime

WORKDIR /app

# Buat non-root user & group untuk keamanan container
RUN addgroup -S -g 10001 cazka && \
    adduser -S -u 10001 -G cazka cazka && \
    mkdir -p /app/config /tmp && \
    chown -R cazka:cazka /app /tmp

# Copy hasil ekstraksi Spring Boot layers berdasarkan urutan frekuensi perubahan
COPY --from=builder --chown=cazka:cazka /workspace/extracted/dependencies/ ./
COPY --from=builder --chown=cazka:cazka /workspace/extracted/spring-boot-loader/ ./
COPY --from=builder --chown=cazka:cazka /workspace/extracted/snapshot-dependencies/ ./
COPY --from=builder --chown=cazka:cazka /workspace/extracted/application/ ./

# Optimasi JVM untuk container (hemat memori & startup cepat)
ENV JAVA_TOOL_OPTIONS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"

USER cazka:cazka

EXPOSE 8888

HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
    CMD wget --no-verbose --tries=1 --spider http://localhost:${CAZKA_SERVER_PORT:-8888}/actuator/health/readiness || exit 1

ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
