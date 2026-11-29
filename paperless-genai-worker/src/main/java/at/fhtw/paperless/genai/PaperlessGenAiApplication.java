package at.fhtw.paperless.genai;

import at.fhtw.paperless.messaging.ProcessingTopology;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import(ProcessingTopology.class)
public class PaperlessGenAiApplication {
    public static void main(String[] args) { SpringApplication.run(PaperlessGenAiApplication.class, args); }
}
