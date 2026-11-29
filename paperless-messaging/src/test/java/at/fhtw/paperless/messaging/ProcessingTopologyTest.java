package at.fhtw.paperless.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Queue;
import static org.junit.jupiter.api.Assertions.*;

class ProcessingTopologyTest {
    @Test void broadcastsOcrToIndependentIndexingAndGenAiQueues() {
        var topology = new ProcessingTopology().processingQueues();
        var bindings = topology.getDeclarablesByType(Binding.class);
        assertEquals(2, bindings.size());
        assertTrue(bindings.stream().allMatch(b -> b.getExchange().equals(ProcessingTopology.OCR_COMPLETED)));
        assertTrue(bindings.stream().anyMatch(b -> b.getDestination().equals(ProcessingTopology.INDEX)));
        assertTrue(bindings.stream().anyMatch(b -> b.getDestination().equals(ProcessingTopology.GENAI)));
        var genai = topology.getDeclarablesByType(Queue.class).stream()
                .filter(q -> q.getName().equals(ProcessingTopology.GENAI)).findFirst().orElseThrow();
        assertTrue(genai.isDurable());
        assertEquals("paperless.genai.failed", genai.getArguments().get("x-dead-letter-routing-key"));
    }
}
