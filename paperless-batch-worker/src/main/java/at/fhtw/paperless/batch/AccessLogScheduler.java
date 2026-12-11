package at.fhtw.paperless.batch;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

// Triggers imports on the configured schedule in the configured time zone.
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "paperless.batch.run-once", havingValue = "false", matchIfMissing = true)
public class AccessLogScheduler {
    private final AccessLogBatchService service;

    public AccessLogScheduler(AccessLogBatchService service) { this.service = service; }

    @Scheduled(cron = "${paperless.batch.cron}", zone = "${paperless.batch.zone}")
    public void run() { service.processAvailable(); }
}
