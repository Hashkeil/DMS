package at.fhtw.paperless.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ProcessingTopology {
    public static final String OCR_COMPLETED = "paperless.ocr.completed";
    public static final String INDEX = "paperless.index";
    public static final String GENAI = "paperless.genai";
    public static final String RESULTS = "paperless.summary.results";

    @Bean
    Declarables processingQueues() {
        var exchange = new FanoutExchange(OCR_COMPLETED, true, false);
        var index = QueueBuilder.durable(INDEX).build();
        var genai = workQueue(GENAI);
        return new Declarables(exchange, index, genai, workQueue(RESULTS),
                QueueBuilder.durable(GENAI + ".failed").build(),
                QueueBuilder.durable(RESULTS + ".failed").build(),
                BindingBuilder.bind(index).to(exchange), BindingBuilder.bind(genai).to(exchange));
    }

    private Queue workQueue(String name) {
        return QueueBuilder.durable(name).deadLetterExchange("")
                .deadLetterRoutingKey(name + ".failed").build();
    }
}
