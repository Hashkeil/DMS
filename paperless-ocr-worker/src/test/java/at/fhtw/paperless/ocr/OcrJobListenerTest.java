package at.fhtw.paperless.ocr;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OcrJobListenerTest {
    final OcrService ocr = mock(OcrService.class);
    final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    final OcrJobListener listener = new OcrJobListener(JsonMapper.builder().build(), ocr, rabbit);
    Message message(String json) { return new Message(json.getBytes(), new MessageProperties()); }
    @Test void runsOcrAndForwardsTextToIndexQueue() throws Exception {
        when(ocr.extractText(any())).thenReturn("Hello World");
        doAnswer(call -> {
            var correlation = call.getArgument(3, org.springframework.amqp.rabbit.connection.CorrelationData.class);
            correlation.getFuture().complete(new org.springframework.amqp.rabbit.connection.CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(org.springframework.amqp.rabbit.connection.CorrelationData.class));
        listener.receive(message("""
            {"documentId":1,"filename":"test.pdf","storageKey":"12345678-1234-1234-1234-123456789abc.pdf"}
            """));
        verify(rabbit).send(eq(at.fhtw.paperless.messaging.ProcessingTopology.OCR_COMPLETED), eq(""),
                any(Message.class), any(org.springframework.amqp.rabbit.connection.CorrelationData.class));
    }
    @Test void rejectsMalformedJsonWithoutRequeue() {
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.receive(message("{")));
    }
    @Test void rejectsMissingFieldsWithoutRequeue() {
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.receive(message("{}")));
    }
    @Test void rejectsUnsafeStorageKey() {
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.receive(message("""
            {"documentId":1,"filename":"test.pdf","storageKey":"../outside.pdf"}
            """)));
    }
}
