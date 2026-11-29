package at.fhtw.paperless.genai.messaging;

import at.fhtw.paperless.messaging.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class SummaryResultPublisher {
    private final ConfirmedPublisher publisher;
    public SummaryResultPublisher(RabbitTemplate rabbit, ObjectMapper json) {
        publisher = new ConfirmedPublisher(rabbit, json);
    }
    public void publish(SummaryResultEvent event) {
        event.validate();
        publisher.send("", ProcessingTopology.RESULTS, event);
    }
}
