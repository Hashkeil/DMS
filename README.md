# Paperless Document Management System

A document management application for uploading PDFs, extracting text with OCR, searching document contents and generating AI summaries. A scheduled worker also imports external document-access logs from XML into PostgreSQL.

Repository: [Hashkeil/DMS](https://github.com/Hashkeil/DMS)

## Architecture

Java 25 · Spring Boot · Maven · Angular · Docker Compose

```text
Web UI → REST API → PostgreSQL (metadata and summaries)
                 → RustFS (PDF storage)
                 → RabbitMQ → OCR worker → Elasticsearch
                                         → GenAI worker → Gemini
External XML files → Batch worker → PostgreSQL
```

The OCR worker uses Ghostscript and Tesseract. Summary results return through RabbitMQ and are saved by the REST service. The UI displays processing status and saved summaries.

## Run locally

Start Docker Desktop with Linux containers. Run these commands from the repository root:

```powershell
# First setup only; preserve an existing .env.
Copy-Item .env.example .env
# Set GEMINI_API_KEY and GEMINI_MODEL in .env for live summaries.
docker compose build
docker compose up -d --wait --wait-timeout 240
docker compose ps
```

Open [http://localhost/](http://localhost/). The API is available at `/api` through the same address. Upload a PDF, wait for processing, search its contents and open its summary.

Startup does not require a Gemini key; live summaries do. Keep `.env` and API keys out of version control. If port 8080 is occupied, set `UI_ALT_PORT=8082` in `.env` and run Compose again. Port 80 remains available.

```powershell
docker compose logs --tail=100 paperless-rest paperless-ocr-worker paperless-genai-worker
docker compose down
```

## Tests

Java tests require JDK 25 and Maven 3.9+. Frontend development requires Node.js and npm.

```powershell
mvn clean test
cd paperless-ui
npm ci
npm test
npm run build
cd ..
```

Run the full integration suite with Docker running:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-integration.ps1
```

Linux/macOS: `bash scripts/test-integration.sh`.

The suite verifies PDF upload, real OCR, search, summary persistence and XML imports, including duplicates and invalid input. Only Google's API is replaced by a test server; no real API key is needed. Browser clicks are not automated. Success prints `OK`; failures return a nonzero exit code.

Tests use an isolated Compose project and remove its containers and volumes afterwards. Normal application data is preserved. Logs are saved to `artifacts/integration.log`. Run only one integration suite at a time.

## Scheduled XML import

The batch worker reads `access-*.xml` from `batch-data/input` daily at **01:00 Europe/Vienna**. Configure schedule, folders, pattern and size limit through the `BATCH_*` settings in `.env.example`. The XML schema is in `paperless-batch-worker/src/main/resources/access-logs.xsd`; examples are in `samples/access-logs/`.

With the application running, import a sample immediately:

```powershell
New-Item -ItemType Directory -Force batch-data/input | Out-Null
Copy-Item samples/access-logs/access-demo.xml batch-data/input/access-demo.part
Move-Item batch-data/input/access-demo.part batch-data/input/access-demo.xml
docker compose run --rm --no-deps -e BATCH_RUN_ONCE=true paperless-batch-worker
```

Publish completed files by renaming `.part` to `.xml`. Each file is saved in one transaction, then archived in `batch-data/archive`. Identical imports do not create duplicate events. Invalid files go to `batch-data/failed`; database failures leave input files available for retry.

Verify the results (default database/user):

```powershell
docker compose exec postgres psql -U paperless -d paperless -c "SELECT source, batch_id, event_count, inserted_count FROM batch.access_log_imports;"
docker compose exec postgres psql -U paperless -d paperless -c "SELECT event_id, document_reference, action, outcome FROM batch.document_access_logs ORDER BY event_id;"
```

The first sample creates three access events and one import record. Repeating it leaves the counts unchanged.

## Build certificates

If HTTPS inspection causes `PKIX` errors during Docker builds, supply your trusted public CA certificate as a PEM file:

```powershell
$env:BUILD_CA_FILE = (Resolve-Path artifacts/build-ca.pem).Path
docker compose -f docker-compose.yml -f compose.build-ca.yml build
```

The integration scripts also recognize `BUILD_CA_FILE`. This optional configuration keeps TLS verification enabled; it is unnecessary on networks without HTTPS inspection.

## Continuous integration

GitHub Actions runs Java tests, frontend checks and integration tests. Separate CodeQL and Dependency Review workflows provide security checks. Branch protection should require passing checks before merging.
