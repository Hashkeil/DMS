import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

REQUESTS = []
SUMMARY = "Das Dokument beschreibt Hello Paperless und einen erfolgreichen Integrationstest."


# Emulates only Google's HTTP boundary while checking the actual worker request.
class GeminiHandler(BaseHTTPRequestHandler):
    def reply(self, status, body):
        data = json.dumps(body).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path == "/health":
            self.reply(200, {"status": "ok"})
        elif self.path == "/requests":
            self.reply(200, REQUESTS)
        else:
            self.reply(404, {})

    def do_POST(self):
        try:
            request = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
            text = request["input"][0]["content"]
            valid = (self.path == "/v1beta/interactions"
                     and self.headers.get("x-goog-api-key") == "integration-test-key"
                     and request["model"] == "integration-test-model"
                     and request["input"][0]["type"] == "user_input"
                     and "German" in request["system_instruction"]
                     and "Hello" in text and "Paperless" in text)
            if not valid:
                self.reply(400, {"error": "Unexpected request or missing OCR text"})
                return
            REQUESTS.append({"model": request["model"], "text": text})
            self.reply(200, {"status": "completed", "steps": [
                {"type": "model_output", "content": [{"type": "text", "text": SUMMARY}]}]})
        except (ValueError, KeyError, TypeError, IndexError):
            self.reply(400, {"error": "Malformed request"})


if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", 8090), GeminiHandler).serve_forever()
