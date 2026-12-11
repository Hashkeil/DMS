package at.fhtw.paperless.batch;

import java.nio.file.Path;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.scheduling.support.CronExpression;

// Validates the scheduler and filesystem settings before processing starts.
@ConfigurationProperties("paperless.batch")
public record BatchProperties(Path input, Path archive, Path failed, String pattern,
                              String cron, String zone, boolean runOnce, int maxBytes) {
    public BatchProperties {
        if (input == null || archive == null || failed == null || pattern == null || pattern.isBlank()
                || maxBytes < 1 || maxBytes > 10 * 1024 * 1024) {
            throw new IllegalArgumentException("Invalid batch folders, pattern or file size limit");
        }
        input = input.toAbsolutePath().normalize();
        archive = archive.toAbsolutePath().normalize();
        failed = failed.toAbsolutePath().normalize();
        if (input.equals(archive) || input.equals(failed) || archive.equals(failed)) {
            throw new IllegalArgumentException("Input, archive and failed folders must differ");
        }
        java.nio.file.FileSystems.getDefault().getPathMatcher("glob:" + pattern);
        CronExpression.parse(cron);
        ZoneId.of(zone);
    }
}
