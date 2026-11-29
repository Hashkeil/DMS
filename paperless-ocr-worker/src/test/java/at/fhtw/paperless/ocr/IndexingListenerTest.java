package at.fhtw.paperless.ocr;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import tools.jackson.databind.json.JsonMapper;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class IndexingListenerTest {
    @Test void recoversAfterUnavailableIndex() throws Exception { exercise(503, 201, 2); }
    @Test void stopsAfterThreeTransientFailures() throws Exception { exercise(429, 429, 3); }
    @Test void rejectsBadRequestWithoutRetry() throws Exception { exercise(400, 400, 1); }

    private void exercise(int first, int later, int expectedAttempts) throws Exception {
        var attempts = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/documents/_doc/7", exchange -> {
            int status = attempts.incrementAndGet() == 1 ? first : later;
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        try {
            var listener = new IndexingListener(JsonMapper.builder().build(),
                    "http://127.0.0.1:" + server.getAddress().getPort());
            var msg = new Message("{\"documentId\":7,\"content\":\"Hello\"}".getBytes(StandardCharsets.UTF_8));
            if (later == 201) listener.receive(msg);
            else assertThrows(Exception.class, () -> listener.receive(msg));
            assertEquals(expectedAttempts, attempts.get());
        } finally { server.stop(0); }
    }
}
