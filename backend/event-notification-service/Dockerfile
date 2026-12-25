# syntax=docker/dockerfile:1
# event-notification-service image. Build from the backend folder, because the service needs the common module:
#   docker build -f event-notification-service/Dockerfile -t pp/event-notification-service .
# No secrets in the image: every setting comes from env vars when the container starts
# (see infra/docker-compose.yml). Base images and Maven (mvnw) are pinned, so rebuilds are the same.

FROM eclipse-temurin:21.0.13.1_2-jdk-alpine AS build
WORKDIR /src
COPY . .
# Tests are skipped here because CI runs them. The cache keeps downloaded dependencies between builds;
# "locked" makes parallel builds (compose build) take turns, because Maven breaks if two write it at once.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    ./mvnw -B -ntp -pl event-notification-service -am package -DskipTests \
 && cp event-notification-service/target/event-notification-service-*.jar /app.jar

FROM eclipse-temurin:21.0.13.1_2-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /app.jar app.jar
USER app
ENV SPRING_PROFILES_ACTIVE=docker \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8085
HEALTHCHECK --interval=10s --timeout=5s --start-period=90s --retries=6 \
  CMD wget -q -O /dev/null http://127.0.0.1:8085/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
