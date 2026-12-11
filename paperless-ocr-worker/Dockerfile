FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
COPY paperless-batch-worker/pom.xml paperless-batch-worker/pom.xml
COPY paperless-rest/pom.xml paperless-rest/pom.xml
COPY paperless-ocr-worker/pom.xml paperless-ocr-worker/pom.xml
COPY paperless-messaging/pom.xml paperless-messaging/pom.xml
COPY paperless-genai-worker/pom.xml paperless-genai-worker/pom.xml
COPY paperless-messaging/src paperless-messaging/src
COPY paperless-ocr-worker/src paperless-ocr-worker/src
RUN --mount=type=secret,id=build_ca if [ -f /run/secrets/build_ca ]; then keytool -importcert -noprompt -trustcacerts -cacerts -storepass changeit -alias local-build-ca -file /run/secrets/build_ca; fi && mvn --batch-mode --no-transfer-progress -pl paperless-ocr-worker -am clean verify

FROM eclipse-temurin:25-jre
RUN apt-get update && apt-get install -y --no-install-recommends ghostscript tesseract-ocr && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /build/paperless-ocr-worker/target/paperless-ocr-worker.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
