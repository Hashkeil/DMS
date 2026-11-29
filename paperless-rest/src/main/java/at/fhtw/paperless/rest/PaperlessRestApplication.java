package at.fhtw.paperless.rest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.context.annotation.Import(at.fhtw.paperless.messaging.ProcessingTopology.class)
public class PaperlessRestApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaperlessRestApplication.class, args);
    }
}
