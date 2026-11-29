package at.fhtw.paperless.genai.service;

import at.fhtw.paperless.genai.exception.SummaryGenerationException;
import org.junit.jupiter.api.*;
import tools.jackson.databind.json.JsonMapper;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class GeminiDocumentSummarizerTest {
    private final HttpClient http = mock(HttpClient.class);
    private GeminiDocumentSummarizer client;
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private int firstStatus = 200, laterStatus = 200;
    private String response = """
            {"status":"completed","steps":[{"type":"thought"},{"type":"model_output","content":[{"type":"text","text":"Eine kurze Zusammenfassung."}]}]}
            """;

    @BeforeEach void start() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenAnswer(call -> {
            var request = call.getArgument(0, HttpRequest.class);
            assertEquals("https://generativelanguage.googleapis.com/v1beta/interactions", request.uri().toString());
            assertEquals("test-key", request.headers().firstValue("x-goog-api-key").orElseThrow());
            assertEquals(java.time.Duration.ofSeconds(2), request.timeout().orElseThrow());
            var subscriber = HttpResponse.BodySubscribers.ofByteArray();
            request.bodyPublisher().orElseThrow().subscribe(new java.util.concurrent.Flow.Subscriber<java.nio.ByteBuffer>() {
                public void onSubscribe(java.util.concurrent.Flow.Subscription subscription) { subscriber.onSubscribe(subscription); }
                public void onNext(java.nio.ByteBuffer item) { subscriber.onNext(java.util.List.of(item)); }
                public void onError(Throwable failure) { subscriber.onError(failure); }
                public void onComplete() { subscriber.onComplete(); }
            });
            requestBody.set(new String(subscriber.getBody().toCompletableFuture().join(), StandardCharsets.UTF_8));
            int status = calls.incrementAndGet() == 1 ? firstStatus : laterStatus;
            var result = mock(HttpResponse.class);
            when(result.statusCode()).thenReturn(status);
            when(result.body()).thenReturn(response);
            when(result.headers()).thenReturn(HttpHeaders.of(java.util.Map.of(), (a, b) -> true));
            return result;
        });
        client = new GeminiDocumentSummarizer(JsonMapper.builder().build(), "test-key", "test-model",
                "https://generativelanguage.googleapis.com", 2, 0, 1000, http);
    }

    @Test void extractsTextAndEscapesDocumentContent() {
        assertEquals("Eine kurze Zusammenfassung.", client.summarize("A \"quote\"\nnext line"));
        var body = JsonMapper.builder().build().readTree(requestBody.get());
        assertEquals("test-model", body.path("model").asText());
        assertEquals("user_input", body.path("input").path(0).path("type").asText());
        assertEquals("A \"quote\"\nnext line", body.path("input").path(0).path("content").asText());
        assertTrue(body.has("system_instruction"));
    }
    @Test void retriesTransientFailure() {
        firstStatus = 503;
        assertFalse(client.summarize("Text").isBlank());
        assertEquals(2, calls.get());
    }
    @Test void capsRateLimitRetries() {
        firstStatus = laterStatus = 429;
        assertEquals("RATE_LIMITED", assertThrows(SummaryGenerationException.class, () -> client.summarize("Text")).code());
        assertEquals(3, calls.get());
    }
    @Test void doesNotRetryInvalidCredentials() {
        firstStatus = 403;
        assertEquals("API_AUTH_FAILED", assertThrows(SummaryGenerationException.class, () -> client.summarize("Text")).code());
        assertEquals(1, calls.get());
    }
    @Test void reportsUnavailableModelWithoutRetrying() {
        firstStatus = 404;
        assertEquals("MODEL_UNAVAILABLE", assertThrows(SummaryGenerationException.class, () -> client.summarize("Text")).code());
        assertEquals(1, calls.get());
    }
    @Test void rejectsEmptyAndOversizedInputWithoutSending() {
        assertThrows(SummaryGenerationException.class, () -> client.summarize(" "));
        assertThrows(SummaryGenerationException.class, () -> client.summarize("x".repeat(1001)));
        assertEquals(0, calls.get());
    }
    @Test void rejectsBlockedResponse() {
        response = "{\"status\":\"failed\",\"steps\":[]}";
        assertEquals("BLOCKED_OR_INCOMPLETE_RESPONSE", assertThrows(SummaryGenerationException.class, () -> client.summarize("Text")).code());
    }
    @Test void rejectsEmptyCandidate() {
        response = "{\"status\":\"completed\",\"steps\":[{\"type\":\"model_output\",\"content\":[]}]}";
        assertEquals("INVALID_RESPONSE", assertThrows(SummaryGenerationException.class, () -> client.summarize("Text")).code());
    }
    @Test void rejectsMalformedJson() {
        response = "not JSON";
        assertEquals("INVALID_RESPONSE", assertThrows(SummaryGenerationException.class, () -> client.summarize("Text")).code());
    }
    @Test void boundsNetworkTimeoutRetries() throws Exception {
        doThrow(new HttpTimeoutException("timeout")).when(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        assertEquals("PROVIDER_UNAVAILABLE", assertThrows(SummaryGenerationException.class, () -> client.summarize("Text")).code());
        verify(http, times(3)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }
    @Test void restoresInterruptFlag() throws Exception {
        doThrow(new InterruptedException()).when(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        try {
            assertEquals("INTERRUPTED", assertThrows(SummaryGenerationException.class, () -> client.summarize("Text")).code());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
    }
}
