package at.fhtw.paperless.rest.service;

import at.fhtw.paperless.messaging.SummaryResultEvent;
import at.fhtw.paperless.rest.entity.Document;
import at.fhtw.paperless.rest.repository.DocumentRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class DocumentSummaryServiceTest {
    final DocumentRepository documents = mock(DocumentRepository.class);
    final DocumentSummaryService service = new DocumentSummaryService(documents);
    final String key = "12345678-1234-1234-1234-123456789abc.pdf";
    SummaryResultEvent result() { return new SummaryResultEvent(1L, key, "READY", "Summary", "test-model", Instant.now(), null); }
    Document document() {
        var document = new Document(); document.setStorageKey(key); document.setSummaryStatus("PENDING");
        when(documents.findForSummaryUpdate(1L)).thenReturn(Optional.of(document));
        return document;
    }
    @Test void persistsSummaryAndStatus() {
        var document = document(); service.save(result());
        assertEquals("Summary", document.getSummary());
        assertEquals("READY", document.getSummaryStatus());
        verify(documents).saveAndFlush(document);
    }
    @Test void ignoresRedeliveryAfterSuccess() {
        var document = document(); document.setSummaryStatus("READY");
        service.save(result()); verify(documents, never()).saveAndFlush(any());
    }
    @Test void ignoresOldPdfResult() {
        document().setStorageKey("another.pdf");
        service.save(result()); verify(documents, never()).saveAndFlush(any());
    }
    @Test void ignoresMissingOrDeletedDocument() {
        when(documents.findForSummaryUpdate(1L)).thenReturn(Optional.empty());
        service.save(result());
        verify(documents, never()).saveAndFlush(any());
    }
    @Test void propagatesDatabaseFailure() {
        document(); doThrow(new IllegalStateException("DB down")).when(documents).saveAndFlush(any());
        assertThrows(IllegalStateException.class, () -> service.save(result()));
    }
}
