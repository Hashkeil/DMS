package at.fhtw.paperless.messaging;

import java.time.Instant;
import java.util.Set;

public record SummaryResultEvent(Long documentId, String storageKey, String status,
                                 String summary, String model, Instant generatedAt, String errorCode) {
    public void validate() {
        if (documentId == null || documentId <= 0 || storageKey == null
                || !storageKey.matches("[0-9a-f-]{36}\\.pdf") || status == null
                || !Set.of("READY", "FAILED", "SKIPPED").contains(status)
                || model == null || model.isBlank() || model.length() > 120 || generatedAt == null
                || (errorCode != null && !errorCode.matches("[A-Z_]{1,80}"))
                || (status.equals("READY") && (summary == null || summary.isBlank()
                    || summary.length() > 12000 || errorCode != null))
                || (!status.equals("READY") && (summary != null || errorCode == null))) {
            throw new IllegalArgumentException("Invalid summary result");
        }
    }
}
