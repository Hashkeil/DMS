package at.fhtw.paperless.messaging;

public record OcrCompletedEvent(Long documentId, String storageKey, String content, String errorCode) {
    public void validate() {
        if (documentId == null || documentId <= 0 || storageKey == null
                || !storageKey.matches("[0-9a-f-]{36}\\.pdf") || content == null
                || (errorCode != null && !errorCode.equals("OCR_FAILED"))) {
            throw new IllegalArgumentException("Invalid OCR result");
        }
    }
}
