# syntax=docker/dockerfile:1

# ---------- build ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace

# Copy POMs first for better dependency layer caching.
COPY pom.xml .
COPY decision-engine-core/pom.xml decision-engine-core/
COPY decision-engine-api/pom.xml decision-engine-api/
COPY decision-engine-sdk/pom.xml decision-engine-sdk/
COPY decision-engine-conductor/pom.xml decision-engine-conductor/

COPY decision-engine-core/src decision-engine-core/src
COPY decision-engine-api/src decision-engine-api/src

RUN mvn -B -q -DskipTests -pl decision-engine-api -am package

# ---------- runtime ----------
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app

RUN groupadd --system app && useradd --system --gid app --home-dir /app app
COPY --from=build /workspace/decision-engine-api/target/decision-engine-api-*.jar /app/app.jar
RUN chown -R app:app /app
USER app

EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseContainerSupport"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
