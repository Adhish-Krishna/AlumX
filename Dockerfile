# syntax=docker/dockerfile:1

# ---- Stage 1: Build & extract layered Spring Boot JAR ----
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build

# Copy Maven wrapper and pom.xml first for better dependency layer caching
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

# Copy backend source and build the executable JAR without tests
COPY src/ src/
RUN ./mvnw -B -DskipTests clean package \
    && JAR_FILE="$(ls target/*.jar | grep -v '\.original$' | head -n 1)" \
    && cp "${JAR_FILE}" /build/app.jar \
    && java -Djarmode=tools -jar /build/app.jar extract --layers --launcher --destination /build/extracted

# ---- Stage 2: Build minimal custom Java 21 runtime with jlink ----
FROM eclipse-temurin:21-jdk-alpine AS jre-builder
RUN apk add --no-cache binutils

COPY --from=builder /build/extracted/dependencies/ /tmp/deps/
COPY --from=builder /build/extracted/application/ /tmp/app/

# Detect required modules from the extracted Spring Boot layers and add runtime-loaded JDK modules
# (TLS/ECDSA for PostgreSQL SSL, SCRAM/GSS auth, JDBC, JMX/HikariCP, ByteBuddy/Spring proxies)
RUN DEPS="$(jdeps \
      --ignore-missing-deps \
      --print-module-deps \
      --recursive \
      --multi-release 21 \
      --class-path '/tmp/deps/BOOT-INF/lib/*' \
      /tmp/app/BOOT-INF/classes 2>/dev/null || true)" \
    && EXTRA_MODULES="java.base,java.logging,java.xml,java.sql,java.naming,java.instrument,java.management,java.security.jgss,jdk.crypto.ec,jdk.unsupported" \
    && MODULES="${DEPS:+${DEPS},}${EXTRA_MODULES}" \
    && jlink \
      --add-modules "${MODULES}" \
      --strip-debug \
      --no-man-pages \
      --no-header-files \
      --compress=zip-6 \
      --output /jre \
    && rm -rf /tmp/deps /tmp/app

# ---- Stage 3: Minimal production runtime image ----
FROM alpine:3.21 AS runtime

ENV JAVA_HOME=/opt/java \
    PATH="/opt/java/bin:${PATH}" \
    LANG=C.UTF-8 \
    PORT=8080 \
    JAVA_OPTS="-XX:+UseContainerSupport -XX:+UseSerialGC -XX:InitialRAMPercentage=25.0 -XX:MaxRAMPercentage=75.0 -XX:MaxMetaspaceSize=128m -XX:TieredStopAtLevel=1 -Xss256k -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom -Duser.timezone=UTC"

# Create non-root runtime user and install minimal native libs required by JVM (musl/zlib/libstdc++)
RUN addgroup -S appgroup && adduser -S appuser -G appgroup \
    && apk add --no-cache libstdc++ tzdata ca-certificates

WORKDIR /app

COPY --from=jre-builder /jre /opt/java

# Copy Spring Boot layers from least to most frequently changing
COPY --from=builder --chown=appuser:appgroup /build/extracted/dependencies/ ./
COPY --from=builder --chown=appuser:appgroup /build/extracted/spring-boot-loader/ ./
COPY --from=builder --chown=appuser:appgroup /build/extracted/snapshot-dependencies/ ./
COPY --from=builder --chown=appuser:appgroup /build/extracted/application/ ./

USER appuser
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD wget -q -O /dev/null "http://127.0.0.1:${PORT}/actuator/health" || exit 1

ENTRYPOINT ["sh", "-c", "exec java ${JAVA_OPTS} org.springframework.boot.loader.launch.JarLauncher"]
