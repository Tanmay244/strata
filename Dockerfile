FROM maven:3.9.9-eclipse-temurin-17 AS build

WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -ntp -DskipTests package

FROM eclipse-temurin:17-jre-jammy

WORKDIR /app
RUN groupadd --system strata \
    && useradd --system --gid strata --home-dir /app strata
COPY --from=build --chown=strata:strata \
    /workspace/target/strata-0.0.1-SNAPSHOT.jar /app/strata.jar

USER strata
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/strata.jar"]
