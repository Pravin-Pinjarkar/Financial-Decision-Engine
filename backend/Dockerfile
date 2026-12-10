# syntax=docker/dockerfile:1

# ── Stage 1: Maven Build (Java 17) ────────────────────────────────────────────
FROM maven:3.9.9-eclipse-temurin-17 AS builder
WORKDIR /build

COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

# ── Stage 2: Minimal JRE 17 Runtime ───────────────────────────────────────────
FROM eclipse-temurin:17-jre
WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system finview && useradd --system --gid finview finview

COPY --from=builder /build/target/finview-platform-*.jar /app/app.jar
RUN chown -R finview:finview /app

USER finview

ENV PORT=8080
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
  CMD ["sh", "-c", "curl -fsS http://127.0.0.1:${PORT:-8080}/api/health || exit 1"]

ENTRYPOINT ["sh", "-c", "java ${JAVA_OPTS:-} -Dserver.address=0.0.0.0 -Dserver.port=${PORT:-8080} -jar /app/app.jar"]
