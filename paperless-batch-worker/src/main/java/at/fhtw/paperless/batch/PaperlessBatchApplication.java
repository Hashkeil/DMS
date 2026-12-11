package at.fhtw.paperless.batch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

// Starts the scheduled importer or executes one import run and exits.
@SpringBootApplication
@EnableConfigurationProperties(BatchProperties.class)
public class PaperlessBatchApplication {
    public static void main(String[] args) {
        var context = SpringApplication.run(PaperlessBatchApplication.class, args);
        if (context.getBean(BatchProperties.class).runOnce()) {
            int failures = context.getBean(AccessLogBatchService.class).processAvailable();
            int code = SpringApplication.exit(context, () -> failures == 0 ? 0 : 1);
            System.exit(code);
        }
    }
}
