CREATE SCHEMA IF NOT EXISTS batch;

CREATE TABLE IF NOT EXISTS batch.access_log_imports (
    source varchar(100) NOT NULL,
    batch_id varchar(100) NOT NULL,
    checksum char(64) NOT NULL,
    filename text NOT NULL,
    event_count integer NOT NULL CHECK (event_count > 0),
    inserted_count integer NOT NULL DEFAULT 0 CHECK (inserted_count >= 0),
    imported_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (source, batch_id)
);

CREATE TABLE IF NOT EXISTS batch.document_access_logs (
    source varchar(100) NOT NULL,
    event_id varchar(100) NOT NULL,
    batch_id varchar(100) NOT NULL,
    occurred_at timestamptz NOT NULL,
    document_reference varchar(255) NOT NULL,
    actor varchar(255) NOT NULL,
    action varchar(20) NOT NULL CHECK (action IN ('VIEW', 'DOWNLOAD', 'PRINT')),
    outcome varchar(20) NOT NULL CHECK (outcome IN ('SUCCESS', 'DENIED', 'ERROR')),
    PRIMARY KEY (source, event_id),
    FOREIGN KEY (source, batch_id) REFERENCES batch.access_log_imports(source, batch_id)
);
CREATE INDEX IF NOT EXISTS access_logs_document_time ON batch.document_access_logs(document_reference, occurred_at);
