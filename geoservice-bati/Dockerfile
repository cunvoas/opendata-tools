# Image de dev/prod légère pour geoservice-bati (build multi-étapes)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package

FROM docker.io/bellsoft/hardened-liberica-runtime-container:jdk-27-musl@sha256:42abfe1a78915432299b2cd96e6f724952696dceb6b9d4e1a65aeca243fec9a6
WORKDIR /app
RUN groupadd --system bati && useradd --system --gid bati --home-dir /app bati
COPY --from=build /workspace/target/geoservice-bati-*.jar /app/app.jar
USER bati
EXPOSE 8981
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
