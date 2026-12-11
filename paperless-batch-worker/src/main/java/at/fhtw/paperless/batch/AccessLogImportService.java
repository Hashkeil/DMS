package at.fhtw.paperless.batch;

import java.sql.Timestamp;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Commits one file atomically and rejects conflicting reuse of batch or event IDs.
@Service
public class AccessLogImportService {
    private final JdbcTemplate jdbc;

    public AccessLogImportService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public int save(AccessLogBatch batch, String checksum, String filename) {
        int inserted = jdbc.update("""
                INSERT INTO batch.access_log_imports(source, batch_id, checksum, filename, event_count)
                VALUES (?, ?, ?, ?, ?) ON CONFLICT (source, batch_id) DO NOTHING
                """, batch.source(), batch.batchId(), checksum, filename, batch.entries().size());
        var storedChecksum = jdbc.queryForObject("""
                SELECT checksum FROM batch.access_log_imports WHERE source = ? AND batch_id = ?
                """, String.class, batch.source(), batch.batchId());
        if (!checksum.equals(storedChecksum)) {
            throw new InvalidAccessLogException("Batch ID already exists with different content");
        }
        if (inserted == 0) return 0;
        int count = 0;
        for (var entry : batch.entries()) {
            int added = jdbc.update("""
                    INSERT INTO batch.document_access_logs
                    (source, event_id, batch_id, occurred_at, document_reference, actor, action, outcome)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (source, event_id) DO NOTHING
                    """, batch.source(), entry.eventId(), batch.batchId(), Timestamp.from(entry.occurredAt()),
                    entry.documentReference(), entry.actor(), entry.action(), entry.outcome());
            if (added == 0) {
                Boolean matches = jdbc.queryForObject("""
                        SELECT occurred_at = ? AND document_reference = ? AND actor = ? AND action = ? AND outcome = ?
                        FROM batch.document_access_logs WHERE source = ? AND event_id = ?
                        """, Boolean.class, Timestamp.from(entry.occurredAt()), entry.documentReference(), entry.actor(),
                        entry.action(), entry.outcome(), batch.source(), entry.eventId());
                if (!Boolean.TRUE.equals(matches)) throw new InvalidAccessLogException("Event ID has conflicting content");
            }
            count += added;
        }
        jdbc.update("UPDATE batch.access_log_imports SET inserted_count = ? WHERE source = ? AND batch_id = ?",
                count, batch.source(), batch.batchId());
        return count;
    }
}
