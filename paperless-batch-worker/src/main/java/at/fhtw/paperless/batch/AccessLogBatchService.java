package at.fhtw.paperless.batch;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

// Imports complete files under a shared-folder lock and archives only committed results.
@Service
public class AccessLogBatchService {
    private static final Logger log = LoggerFactory.getLogger(AccessLogBatchService.class);
    private final BatchProperties properties;
    private final AccessLogXmlReader reader;
    private final AccessLogImportService importer;
    private final AtomicBoolean running = new AtomicBoolean();

    public AccessLogBatchService(BatchProperties properties, AccessLogXmlReader reader, AccessLogImportService importer) {
        this.properties = properties;
        this.reader = reader;
        this.importer = importer;
    }

    public int processAvailable() {
        if (!running.compareAndSet(false, true)) return 0;
        try {
            Files.createDirectories(properties.input());
            Files.createDirectories(properties.archive());
            Files.createDirectories(properties.failed());
            try (var channel = FileChannel.open(properties.input().resolve(".import.lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE); var lock = channel.tryLock()) {
                if (lock == null) return 0;
                var matcher = FileSystems.getDefault().getPathMatcher("glob:" + properties.pattern());
                try (var files = Files.list(properties.input())) {
                    int failures = 0;
                    for (var file : files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                            .filter(p -> !p.getFileName().toString().equals(".import.lock")
                                    && !p.getFileName().toString().endsWith(".part"))
                            .filter(p -> matcher.matches(p.getFileName())).sorted().toList()) {
                        if (!process(file)) failures++;
                    }
                    return failures;
                }
            }
        } catch (OverlappingFileLockException busy) {
            return 0;
        } catch (IOException failure) {
            log.error("Batch folders unavailable: {}", failure.getClass().getSimpleName());
            return 1;
        } finally {
            running.set(false);
        }
    }

    private boolean process(Path file) {
        try {
            byte[] bytes;
            try (var input = Files.newInputStream(file)) {
                bytes = input.readNBytes(properties.maxBytes() + 1);
            }
            if (bytes.length > properties.maxBytes()) throw new InvalidAccessLogException("File exceeds size limit");
            String checksum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            var batch = reader.read(bytes);
            int count = importer.save(batch, checksum, file.getFileName().toString());
            archive(file, checksum);
            log.info("Access-log import completed: file={}, inserted={}", file.getFileName(), count);
            return true;
        } catch (InvalidAccessLogException invalid) {
            try {
                var target = properties.failed().resolve(java.util.UUID.randomUUID() + "-" + file.getFileName());
                Files.move(file, target);
                log.warn("Access-log file quarantined: file={}, reason={}", file.getFileName(), invalid.getMessage());
            } catch (IOException failure) {
                log.error("Cannot quarantine file {}; retained for retry", file.getFileName());
            }
            return false;
        } catch (Exception failure) {
            log.error("Access-log import incomplete: file={}, failureType={}; retained for retry",
                    file.getFileName(), failure.getClass().getSimpleName());
            return false;
        }
    }

    private void archive(Path file, String checksum) throws Exception {
        var target = properties.archive().resolve(checksum + ".xml");
        if (Files.exists(target)) {
            if (Files.mismatch(file, target) != -1) throw new IOException("Archive content mismatch");
            Files.delete(file);
        } else {
            Files.move(file, target);
        }
    }
}
