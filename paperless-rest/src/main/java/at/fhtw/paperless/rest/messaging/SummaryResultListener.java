package at.fhtw.paperless.rest.messaging;

import at.fhtw.paperless.messaging.*;
import at.fhtw.paperless.rest.service.DocumentSummaryService;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class SummaryResultListener {
    private final ObjectMapper json;
    private final DocumentSummaryService service;
    public SummaryResultListener(ObjectMapper json, DocumentSummaryService service) {
        this.json = json; this.service = service;
    }
    @RabbitListener(queues = ProcessingTopology.RESULTS)
    public void receive(Message message) {
        SummaryResultEvent event;
        try {
            event = json.readValue(message.getBody(), SummaryResultEvent.class);
            event.validate();
        } catch (RuntimeException invalid) {
            throw new AmqpRejectAndDontRequeueException("Invalid summary result");
        }
        service.save(event);
    }
}
