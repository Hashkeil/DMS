package at.fhtw.paperless.messaging;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.ObjectMapper;

public class ConfirmedPublisher {
    private final RabbitTemplate rabbit;
    private final ObjectMapper json;

    public ConfirmedPublisher(RabbitTemplate rabbit, ObjectMapper json) {
        this.rabbit = rabbit;
        this.json = json;
    }

    public void send(String exchange, String routingKey, Object event) {
        var correlation = new CorrelationData(UUID.randomUUID().toString());
        try {
            var message = MessageBuilder.withBody(json.writeValueAsBytes(event))
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                    .setMessageId(correlation.getId()).build();
            rabbit.send(exchange, routingKey, message, correlation);
            if (!correlation.getFuture().get(5, TimeUnit.SECONDS).ack() || correlation.getReturned() != null) {
                throw new IllegalStateException("Message was not accepted or routed");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Message publication interrupted", interrupted);
        } catch (Exception failure) {
            throw new IllegalStateException("Message publication failed", failure);
        }
    }
}
