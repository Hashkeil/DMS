package at.fhtw.paperless.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ConfirmedPublisherTest {
    @Test void publishesPersistentJsonAndWaitsForAcknowledgement() { exercise(true, false, false); }
    @Test void rejectsNegativeAcknowledgement() { exercise(false, false, true); }
    @Test void rejectsUnroutableMessageEvenIfBrokerAcknowledges() { exercise(true, true, true); }
    private void exercise(boolean ack, boolean returned, boolean fails) {
        var rabbit = mock(RabbitTemplate.class);
        doAnswer(call -> {
            var message = call.getArgument(2, Message.class);
            assertEquals(MessageDeliveryMode.PERSISTENT, message.getMessageProperties().getDeliveryMode());
            assertEquals("application/json", message.getMessageProperties().getContentType());
            var correlation = call.getArgument(3, CorrelationData.class);
            if (returned) correlation.setReturned(new ReturnedMessage(message, 312, "NO_ROUTE", "", "missing"));
            correlation.getFuture().complete(new CorrelationData.Confirm(ack, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        var publisher = new ConfirmedPublisher(rabbit, JsonMapper.builder().build());
        if (fails) assertThrows(IllegalStateException.class, () -> publisher.send("exchange", "", java.util.Map.of("id", 1)));
        else publisher.send("exchange", "", java.util.Map.of("id", 1));
    }
}
