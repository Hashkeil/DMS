package at.fhtw.paperless.ocr;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;
import at.fhtw.paperless.messaging.*;

@Configuration
public class  OcrJobListener {
    public static final String INDEX_QUEUE = "paperless.index";
    private static final Logger log = LoggerFactory.getLogger(OcrJobListener.class);
    private final ObjectMapper json;
    private final OcrService ocr;
    private final ConfirmedPublisher publisher;

    public OcrJobListener(ObjectMapper json, OcrService ocr, RabbitTemplate rabbit) {
        this.json = json;
        this.ocr = ocr;
        this.publisher = new ConfirmedPublisher(rabbit, json);
    }

    @Bean
    Queue ocrQueue() {
        return QueueBuilder.durable("paperless.ocr")
                .deadLetterExchange("").deadLetterRoutingKey("paperless.ocr.failed").build();
    }
    @Bean
    Queue failedQueue() { return QueueBuilder.durable("paperless.ocr.failed").build(); }

    @RabbitListener(queues = "paperless.ocr")
    public void receive(Message message) {
        OcrJob event;
        try {
            event = json.readValue(message.getBody(), OcrJob.class);
            if (event.documentId() == null || event.documentId() <= 0
                    || event.filename() == null || event.filename().isBlank() || event.filename().length() > 255
                    || event.storageKey() == null || !event.storageKey().matches("[0-9a-f-]{36}\\.pdf")) {
                throw new IllegalArgumentException("Invalid OCR job fields");
            }
        } catch (RuntimeException failure) {
            throw new AmqpRejectAndDontRequeueException("Invalid OCR job");
        }
        String text;
        try {
            text = ocr.extractText(event.storageKey());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("OCR interrupted", interrupted);
        } catch (Exception failure) {
            log.warn("OCR failed: documentId={}, failureType={}", event.documentId(), failure.getClass().getSimpleName());
            publisher.send(ProcessingTopology.OCR_COMPLETED, "",
                    new OcrCompletedEvent(event.documentId(), event.storageKey(), "", "OCR_FAILED"));
            throw new AmqpRejectAndDontRequeueException("OCR failed; result published");
        }
        log.info("OCR done: documentId={}, characters={}", event.documentId(), text.length());
        publisher.send(ProcessingTopology.OCR_COMPLETED, "",
                new OcrCompletedEvent(event.documentId(), event.storageKey(), text, null));
    }

    public record OcrJob(Long documentId, String filename, String storageKey) {}
    public record OcrResult(Long documentId, String content) {}
}
