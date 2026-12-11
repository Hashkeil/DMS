package at.fhtw.paperless.batch;

import java.time.Instant;
import java.util.List;

// Carries validated external access events independently of local document IDs.
public record AccessLogBatch(String source, String batchId, List<Entry> entries) {
    public AccessLogBatch { entries = List.copyOf(entries); }

    public record Entry(String eventId, Instant occurredAt, String documentReference,
                        String actor, String action, String outcome) {}
}
