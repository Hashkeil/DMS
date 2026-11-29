package at.fhtw.paperless.rest.service;

import at.fhtw.paperless.messaging.SummaryResultEvent;
import at.fhtw.paperless.rest.repository.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DocumentSummaryService {
    private static final Logger log = LoggerFactory.getLogger(DocumentSummaryService.class);
    private final DocumentRepository documents;
    public DocumentSummaryService(DocumentRepository documents) { this.documents = documents; }

    @Transactional
    public void save(SummaryResultEvent event) {
        event.validate();
        var document = documents.findForSummaryUpdate(event.documentId()).orElse(null);
        if (document == null) {
            log.info("Ignoring summary for missing or deleted document: documentId={}", event.documentId());
            return;
        }
        if (!event.storageKey().equals(document.getStorageKey()) || "READY".equals(document.getSummaryStatus())) {
            log.info("Ignoring duplicate or outdated summary: documentId={}", event.documentId());
            return;
        }
        if (!event.status().equals("READY") && document.getSummaryGeneratedAt() != null
                && !event.generatedAt().isAfter(document.getSummaryGeneratedAt())) return;
        document.setSummary(event.summary());
        document.setSummaryStatus(event.status());
        document.setSummaryModel(event.model());
        document.setSummaryGeneratedAt(event.generatedAt());
        document.setSummaryErrorCode(event.errorCode());
        documents.saveAndFlush(document);
        log.info("Summary persisted (transaction pending commit): documentId={}, status={}", event.documentId(), event.status());
    }
}
