package at.fhtw.paperless.ocr;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication
@org.springframework.context.annotation.Import(at.fhtw.paperless.messaging.ProcessingTopology.class)
public class OcrWorkerApplication {
    public static void main(String[] args) { SpringApplication.run(OcrWorkerApplication.class, args); }
}
