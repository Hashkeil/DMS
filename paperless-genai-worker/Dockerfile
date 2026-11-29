FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
COPY paperless-rest/pom.xml paperless-rest/pom.xml
COPY paperless-ocr-worker/pom.xml paperless-ocr-worker/pom.xml
COPY paperless-messaging/pom.xml paperless-messaging/pom.xml
COPY paperless-genai-worker/pom.xml paperless-genai-worker/pom.xml
COPY paperless-messaging/src paperless-messaging/src
COPY paperless-genai-worker/src paperless-genai-worker/src
RUN mvn --batch-mode --no-transfer-progress -pl paperless-genai-worker -am clean verify

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /build/paperless-genai-worker/target/paperless-genai-worker.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
