package at.fhtw.paperless.genai.messaging;

import at.fhtw.paperless.genai.exception.SummaryGenerationException;
import at.fhtw.paperless.genai.service.DocumentSummarizer;
import at.fhtw.paperless.messaging.*;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class GenAiJobListenerTest {
    final DocumentSummarizer summarizer = mock(DocumentSummarizer.class);
    final SummaryResultPublisher publisher = mock(SummaryResultPublisher.class);
    final tools.jackson.databind.ObjectMapper json = JsonMapper.builder().build();
    final GenAiJobListener listener = new GenAiJobListener(json, summarizer, publisher);
    Message message(String content, String error) {
        when(summarizer.model()).thenReturn("test-model");
        return new Message(json.writeValueAsBytes(new OcrCompletedEvent(1L,
                "12345678-1234-1234-1234-123456789abc.pdf", content, error)));
    }
    @Test void publishesSummary() {
        when(summarizer.summarize("Hello")).thenReturn("Summary");
        listener.receive(message("Hello", null));
        verify(publisher).publish(argThat(e -> e.status().equals("READY") && e.summary().equals("Summary")));
    }
    @Test void skipsBlankOcr() {
        listener.receive(message(" ", null));
        verify(summarizer, never()).summarize(any());
        verify(publisher).publish(argThat(e -> e.status().equals("SKIPPED")));
    }
    @Test void propagatesOcrFailureWithoutCallingGemini() {
        listener.receive(message("", "OCR_FAILED"));
        verify(summarizer, never()).summarize(any());
        verify(publisher).publish(argThat(e -> e.errorCode().equals("OCR_FAILED")));
    }
    @Test void reportsProviderFailure() {
        when(summarizer.summarize(any())).thenThrow(new SummaryGenerationException("RATE_LIMITED"));
        listener.receive(message("Hello", null));
        verify(publisher).publish(argThat(e -> e.status().equals("FAILED") && e.summary() == null));
    }
    @Test void doesNotAcknowledgeUnpublishedResult() {
        when(summarizer.summarize(any())).thenReturn("Summary");
        doThrow(new IllegalStateException("Rabbit unavailable")).when(publisher).publish(any());
        assertThrows(IllegalStateException.class, () -> listener.receive(message("Hello", null)));
    }
    @Test void rejectsMalformedMessage() {
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.receive(new Message("{}".getBytes())));
        verifyNoInteractions(publisher);
    }
}
