package at.fhtw.paperless.ocr;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;

class OcrDeadlineTest {
    @Test void terminatesHangingToolEvenWhenStdoutStaysOpen() {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            var failure = assertThrows(IOException.class, () -> OcrService.run(Duration.ofMillis(500),
                    java, "-cp", System.getProperty("java.class.path"), Sleeper.class.getName()));
            assertTrue(failure.getMessage().contains("timed out"));
        });
    }
    public static class Sleeper {
        public static void main(String[] args) throws Exception { Thread.sleep(60_000); }
    }
}
