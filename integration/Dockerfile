FROM python:3.13-slim
WORKDIR /tests
RUN --mount=type=secret,id=build_ca if [ -f /run/secrets/build_ca ]; then export PIP_CERT=/run/secrets/build_ca; fi; pip install --no-cache-dir psycopg[binary]==3.2.9
COPY integration/test_workflow.py integration/gemini_stub.py ./
COPY samples/access-logs /samples
CMD ["python", "-u", "-m", "unittest", "-v", "test_workflow"]
