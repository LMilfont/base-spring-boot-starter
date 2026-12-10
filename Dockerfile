# syntax=docker/dockerfile:1

# ---- Build stage ----
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace

# The Maven wrapper downloads a zip distribution and needs unzip on Alpine.
RUN apk add --no-cache unzip

COPY . .
RUN sh ./mvnw -B -ntp -DskipTests clean package

# ---- Runtime stage ----
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S app && adduser -S app -G app
COPY --from=build --chown=app:app \
    /workspace/evm-spring-boot-sample/target/evm-spring-boot-sample-*.jar /app/app.jar

USER app
EXPOSE 8080

# Tune the JVM for small public demo instances (Koyeb 512 MB, Cloud Run 512 MiB).
# PORT is injected by the platform; SERVER_PORT keeps local runs working.
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75.0 -XX:+UseSerialGC $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar /app/app.jar"]
