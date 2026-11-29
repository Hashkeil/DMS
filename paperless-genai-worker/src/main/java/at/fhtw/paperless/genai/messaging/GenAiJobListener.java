package at.fhtw.paperless.genai.messaging;

import at.fhtw.paperless.genai.exception.SummaryGenerationException;
import at.fhtw.paperless.genai.service.DocumentSummarizer;
import at.fhtw.paperless.messaging.*;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class GenAiJobListener {
    private static final Logger log = LoggerFactory.getLogger(GenAiJobListener.class);
    private final ObjectMapper json;
    private final DocumentSummarizer summarizer;
    private final SummaryResultPublisher publisher;
    public GenAiJobListener(ObjectMapper json, DocumentSummarizer summarizer, SummaryResultPublisher publisher) {
        this.json = json; this.summarizer = summarizer; this.publisher = publisher;
    }

    @RabbitListener(queues = ProcessingTopology.GENAI)
    public void receive(Message message) {
        OcrCompletedEvent event;
        try {
            event = json.readValue(message.getBody(), OcrCompletedEvent.class);
            event.validate();
        } catch (RuntimeException invalid) {
            throw new AmqpRejectAndDontRequeueException("Invalid GenAI event");
        }
        long started = System.nanoTime();
        String summary = null, status = "READY", error = null;
        log.info("Summary requested: documentId={}, jobId={}", event.documentId(), event.storageKey());
        if (event.errorCode() != null) { status = "FAILED"; error = event.errorCode(); }
        else if (event.content().isBlank()) { status = "SKIPPED"; error = "EMPTY_INPUT"; }
        else {
            try {
                summary = summarizer.summarize(event.content());
                if (summary == null || summary.isBlank() || summary.length() > 12000) {
                    throw new SummaryGenerationException("INVALID_RESPONSE");
                }
            } catch (SummaryGenerationException failure) {
                if (Thread.currentThread().isInterrupted()) throw failure;
                status = "FAILED"; error = failure.code(); summary = null;
            }
        }
        publisher.publish(new SummaryResultEvent(event.documentId(), event.storageKey(), status,
                summary, summarizer.model(), Instant.now(), error));
        log.info("Summary result accepted: documentId={}, jobId={}, status={}, code={}, durationMs={}",
                event.documentId(), event.storageKey(), status, error, (System.nanoTime() - started) / 1_000_000);
    }
}
