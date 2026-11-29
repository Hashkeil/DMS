package at.fhtw.paperless.rest.messaging;

import at.fhtw.paperless.messaging.SummaryResultEvent;
import at.fhtw.paperless.rest.service.DocumentSummaryService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class SummaryResultListenerTest {
    final DocumentSummaryService service = mock(DocumentSummaryService.class);
    final tools.jackson.databind.ObjectMapper json = JsonMapper.builder().build();
    final SummaryResultListener listener = new SummaryResultListener(json, service);
    @Test void deserializesAndPassesResultToPersistence() {
        var event = new SummaryResultEvent(7L, "12345678-1234-1234-1234-123456789abc.pdf",
                "READY", "Summary", "test-model", Instant.now(), null);
        listener.receive(new Message(json.writeValueAsBytes(event)));
        verify(service).save(event);
    }
    @Test void rejectsInvalidMessageWithoutDatabaseCall() {
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.receive(new Message("{}".getBytes())));
        verifyNoInteractions(service);
    }
    @Test void databaseFailureRemainsRetryable() {
        doThrow(new IllegalStateException("DB down")).when(service).save(any());
        var event = new SummaryResultEvent(7L, "12345678-1234-1234-1234-123456789abc.pdf",
                "FAILED", null, "test-model", Instant.now(), "RATE_LIMITED");
        assertThrows(IllegalStateException.class, () -> listener.receive(new Message(json.writeValueAsBytes(event))));
    }
}
