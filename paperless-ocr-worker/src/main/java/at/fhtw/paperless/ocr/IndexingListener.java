package at.fhtw.paperless.ocr;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

@Component
public class IndexingListener {
    private static final Logger log = LoggerFactory.getLogger(IndexingListener.class);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).build();
    private final ObjectMapper json;
    private final String elasticUrl;

    public IndexingListener(ObjectMapper json, @Value("${paperless.elasticsearch.url}") String elasticUrl) {
        this.json = json;
        this.elasticUrl = elasticUrl;
    }

    @RabbitListener(queues = OcrJobListener.INDEX_QUEUE)
    public void receive(Message message) throws Exception {
        var tree = json.readTree(message.getBody());
        if (tree.hasNonNull("errorCode")) return;
        var result = new OcrJobListener.OcrResult(tree.path("documentId").asLong(), tree.path("content").asText(""));
        if (result.documentId() <= 0) throw new IllegalArgumentException("Invalid document ID");
        var request = HttpRequest.newBuilder(URI.create(elasticUrl + "/documents/_doc/" + result.documentId()))
                .timeout(java.time.Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(result))).build();
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                var response = http.send(request, HttpResponse.BodyHandlers.discarding());
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    log.info("Indexed document: documentId={}", result.documentId());
                    return;
                }
                if ((status != 429 && status < 500) || attempt == 3) {
                    throw new IllegalStateException("Elasticsearch status " + status);
                }
            } catch (java.io.IOException failure) {
                if (attempt == 3) throw failure;
            }
            Thread.sleep(250L * attempt);
        }
    }
}
