# syntax=docker/dockerfile:1

FROM maven:3.9.16-eclipse-temurin-25 AS build
WORKDIR /workspace

COPY pom.xml .
COPY src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:25-jre-alpine AS runtime
WORKDIR /work

COPY --from=build /workspace/target/quarkus-app/ ./

EXPOSE 8080
ENV QUARKUS_HTTP_HOST=0.0.0.0
ENV QUARKUS_HTTP_PORT=8080
ENV QUARKUS_HTTP_ACCESS_LOG_ENABLED=true

CMD ["java", "-jar", "quarkus-run.jar"]
