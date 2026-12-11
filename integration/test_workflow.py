import hashlib
import json
import time
import unittest
import urllib.error
import urllib.request
import uuid
from pathlib import Path

import psycopg
from gemini_stub import SUMMARY


def wait_for(description, check, timeout=180):
    deadline = time.monotonic() + timeout
    last_error = None
    while time.monotonic() < deadline:
        try:
            result = check()
            if result:
                return result
        except (OSError, psycopg.Error, ValueError) as failure:
            last_error = str(failure)
        time.sleep(1)
    raise AssertionError(f"Timed out waiting for {description}; last error: {last_error}")


def request(path, data=None, headers=None):
    req = urllib.request.Request("http://paperless-ui" + path, data=data, headers=headers or {})
    with urllib.request.urlopen(req, timeout=15) as response:
        return response.status, json.load(response)


def sql(query, params=()):
    with psycopg.connect("host=postgres dbname=paperless user=paperless password=integration-only", connect_timeout=5) as conn:
        with conn.cursor() as cursor:
            cursor.execute(query, params)
            return cursor.fetchall() if cursor.description else []


def pdf_bytes():
    stream = b"BT /F1 24 Tf 72 700 Td (Hello Paperless) Tj 0 -40 Td (Integration test document.) Tj ET"
    objects = [b"<< /Type /Catalog /Pages 2 0 R >>",
               b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
               b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
               b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
               b"<< /Length " + str(len(stream)).encode() + b" >>\nstream\n" + stream + b"\nendstream"]
    data = b"%PDF-1.4\n"
    offsets = [0]
    for number, obj in enumerate(objects, 1):
        offsets.append(len(data))
        data += f"{number} 0 obj\n".encode() + obj + b"\nendobj\n"
    start = len(data)
    data += b"xref\n0 6\n0000000000 65535 f \n"
    data += b"".join(f"{offset:010d} 00000 n \n".encode() for offset in offsets[1:])
    return data + f"trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n{start}\n%%EOF\n".encode()


# Exercises the real upload, OCR, messaging, indexing, summary and persistence path.
class DocumentWorkflowTest(unittest.TestCase):
    def test_pdf_upload_search_and_saved_summary(self):
        wait_for("REST through nginx", lambda: request("/api/documents")[0] == 200)
        wait_for("RustFS readiness", lambda: urllib.request.urlopen(
            "http://rustfs:9000/health/ready", timeout=5).status == 200)
        boundary = "test" + uuid.uuid4().hex
        title = "Integration " + uuid.uuid4().hex
        body = (f"--{boundary}\r\nContent-Disposition: form-data; name=\"title\"\r\n\r\n{title}\r\n"
                f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"HelloWorld.pdf\"\r\n"
                "Content-Type: application/pdf\r\n\r\n").encode()
        body += pdf_bytes() + f"\r\n--{boundary}--\r\n".encode()
        status, created = request("/api/documents/upload", body, {"Content-Type": f"multipart/form-data; boundary={boundary}"})
        self.assertEqual(201, status)
        document_id = created["id"]
        self.assertEqual("PENDING", created["summaryStatus"])

        def summary_ready():
            document = request(f"/api/documents/{document_id}")[1]
            if document["summaryStatus"] in ("FAILED", "SKIPPED"):
                self.fail(f"Summary failed: {document['summaryStatus']} / {document.get('summaryErrorCode')}")
            return document if document["summaryStatus"] == "READY" else None

        document = wait_for("OCR and summary", summary_ready)
        self.assertEqual(SUMMARY, document["summary"])
        wait_for("Elasticsearch search result", lambda: any(
            item["id"] == document_id for item in request("/api/documents/search?q=Hello")[1]))
        row = sql("SELECT title, storage_key, summary, summary_status, summary_model FROM documents WHERE id = %s",
                  (document_id,))[0]
        self.assertEqual(title, row[0])
        self.assertTrue(row[1].endswith(".pdf"))
        self.assertEqual((SUMMARY, "READY", "integration-test-model"), row[2:])
        with urllib.request.urlopen("http://gemini-stub:8090/requests", timeout=5) as response:
            calls = json.load(response)
        self.assertTrue(any("Hello" in call["text"] for call in calls))
        self.assertEqual(SUMMARY, request(f"/api/documents/{document_id}")[1]["summary"])
        print(f"Verified document {document_id}: PDF -> OCR -> search -> summary -> PostgreSQL", flush=True)


# Checks scheduled imports, deduplication, quarantine and rollback against PostgreSQL.
class BatchWorkflowTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        wait_for("batch schema", lambda: sql("SELECT to_regclass('batch.document_access_logs')")[0][0])
        Path("/data/input").mkdir(parents=True, exist_ok=True)

    def submit(self, name, content):
        staging = Path("/data/input") / (name + ".part")
        staging.write_bytes(content)
        path = staging.with_suffix(".xml")
        staging.rename(path)
        wait_for(f"processing {path.name}", lambda: not path.exists(), timeout=45)
        return path

    def test_sample_is_archived_and_reimport_is_idempotent(self):
        token = uuid.uuid4().hex
        content = Path("/samples/access-demo.xml").read_bytes().replace(b"external-portal", token.encode())
        self.submit("access-demo-" + token, content)
        rows = sql("SELECT event_count, inserted_count FROM batch.access_log_imports WHERE source = %s", (token,))
        self.assertEqual([(3, 3)], rows)
        self.assertEqual(3, sql("SELECT count(*) FROM batch.document_access_logs WHERE source = %s", (token,))[0][0])
        event = sql("SELECT document_reference, action, outcome, occurred_at AT TIME ZONE 'UTC' FROM batch.document_access_logs WHERE source = %s AND event_id = 'event-002'", (token,))[0]
        self.assertEqual(("pentest-report", "DOWNLOAD", "SUCCESS"), event[:3])
        self.assertEqual("2026-12-10T09:00:00", event[3].isoformat())
        self.assertTrue((Path("/data/archive") / (hashlib.sha256(content).hexdigest() + ".xml")).exists())
        self.submit("access-renamed-" + token, content)
        self.assertEqual(3, sql("SELECT count(*) FROM batch.document_access_logs WHERE source = %s", (token,))[0][0])
        self.assertEqual(1, sql("SELECT count(*) FROM batch.access_log_imports WHERE source = %s", (token,))[0][0])
        self.submit("access-repeated-events-" + token, content.replace(b"demo-001", b"repeated-events"))
        self.assertEqual([(3, 0)], sql("SELECT event_count, inserted_count FROM batch.access_log_imports WHERE source = %s AND batch_id = 'repeated-events'", (token,)))
        self.assertEqual(3, sql("SELECT count(*) FROM batch.document_access_logs WHERE source = %s", (token,))[0][0])

    def test_invalid_xml_is_quarantined(self):
        token = uuid.uuid4().hex
        content = Path("/samples/invalid/access-invalid.xml").read_bytes().replace(b"external-portal", token.encode())
        path = self.submit("access-invalid-" + token, content)
        self.assertTrue(list(Path("/data/failed").glob("*-" + path.name)))
        self.assertEqual(0, sql("SELECT count(*) FROM batch.access_log_imports WHERE source = %s", (token,))[0][0])

    def test_conflicting_event_rolls_back_whole_file(self):
        token = uuid.uuid4().hex
        original = Path("/samples/access-demo.xml").read_bytes().replace(b"external-portal", token.encode())
        self.submit("access-original-" + token, original)
        conflict = (original.replace(b"demo-001", b"conflicting-batch")
                    .replace(b"event-001", b"new-event")
                    .replace(b'action="DOWNLOAD"', b'action="PRINT"'))
        path = self.submit("access-conflict-" + token, conflict)
        self.assertTrue(list(Path("/data/failed").glob("*-" + path.name)))
        self.assertEqual(3, sql("SELECT count(*) FROM batch.document_access_logs WHERE source = %s", (token,))[0][0])
        self.assertEqual(0, sql("SELECT count(*) FROM batch.access_log_imports WHERE source = %s AND batch_id = 'conflicting-batch'", (token,))[0][0])

    def test_same_batch_id_with_changed_content_is_rejected(self):
        token = uuid.uuid4().hex
        original = Path("/samples/access-demo.xml").read_bytes().replace(b"external-portal", token.encode())
        self.submit("access-first-" + token, original)
        path = self.submit("access-changed-" + token, original.replace(b"demo-user", b"other-user"))
        self.assertTrue(list(Path("/data/failed").glob("*-" + path.name)))
        self.assertEqual(3, sql("SELECT count(*) FROM batch.document_access_logs WHERE source = %s", (token,))[0][0])


if __name__ == "__main__":
    unittest.main(verbosity=2)
