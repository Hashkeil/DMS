package at.fhtw.paperless.batch;

import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessResourceFailureException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Checks archive ordering, retry safety, file selection and shared-folder locking.
class AccessLogBatchServiceTest {
    @TempDir Path root;
    private AccessLogImportService importer;
    private AccessLogBatchService service;
    private Path input;

    @BeforeEach void setup() throws Exception {
        input = Files.createDirectories(root.resolve("input"));
        importer = mock(AccessLogImportService.class);
        service = new AccessLogBatchService(new BatchProperties(input, root.resolve("archive"), root.resolve("failed"),
                "access-*.xml", "0 0 1 * * *", "Europe/Vienna", true, 1048576), new AccessLogXmlReader(), importer);
    }

    @Test void archivesAfterSuccessfulImportAndIgnoresOtherFiles() throws Exception {
        var file = Files.writeString(input.resolve("access-valid.xml"), AccessLogXmlReaderTest.VALID);
        Files.writeString(input.resolve("unfinished.part"), "partial");
        doAnswer(call -> { assertTrue(Files.exists(file)); return 1; })
                .when(importer).save(any(), anyString(), anyString());
        assertEquals(0, service.processAvailable());
        assertFalse(Files.exists(file));
        try (var files = Files.list(root.resolve("archive"))) { assertEquals(1, files.count()); }
        assertTrue(Files.exists(input.resolve("unfinished.part")));
        verify(importer, times(1)).save(any(), anyString(), anyString());
    }

    @Test void retainsFileOnDatabaseFailure() throws Exception {
        var file = Files.writeString(input.resolve("access-valid.xml"), AccessLogXmlReaderTest.VALID);
        when(importer.save(any(), anyString(), anyString())).thenThrow(new DataAccessResourceFailureException("offline"));
        assertEquals(1, service.processAvailable());
        assertTrue(Files.exists(file));
        try (var files = Files.list(root.resolve("failed"))) { assertEquals(0, files.count()); }
    }

    @Test void quarantinesInvalidXmlWithoutWritingToDatabase() throws Exception {
        Files.writeString(input.resolve("access-invalid.xml"), "<broken>");
        assertEquals(1, service.processAvailable());
        verifyNoInteractions(importer);
        try (var files = Files.list(root.resolve("failed"))) { assertEquals(1, files.count()); }
    }

    @Test void retriesArchiveFailureWithoutLosingInput() throws Exception {
        var file = Files.writeString(input.resolve("access-valid.xml"), AccessLogXmlReaderTest.VALID);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        Files.createDirectories(root.resolve("archive"));
        var target = Files.writeString(root.resolve("archive").resolve(hash + ".xml"), "wrong");
        assertEquals(1, service.processAvailable());
        assertTrue(Files.exists(file));
        Files.delete(target);
        assertEquals(0, service.processAvailable());
        assertFalse(Files.exists(file));
        verify(importer, times(2)).save(any(), anyString(), anyString());
    }

    @Test void sharedFolderLockPreventsConcurrentImport() throws Exception {
        Files.writeString(input.resolve("access-valid.xml"), AccessLogXmlReaderTest.VALID);
        try (var channel = FileChannel.open(input.resolve(".import.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.lock()) {
            assertEquals(0, service.processAvailable());
            verifyNoInteractions(importer);
        }
    }

    @Test void rejectsOverlappingFolders() {
        assertThrows(IllegalArgumentException.class, () -> new BatchProperties(input, input, root.resolve("failed"),
                "*.xml", "0 0 1 * * *", "Europe/Vienna", true, 1024));
    }

    @Test void quarantinesOversizedFilesBeforeParsing() throws Exception {
        Files.writeString(input.resolve("access-large.xml"), "x".repeat(1048577));
        assertEquals(1, service.processAvailable());
        verifyNoInteractions(importer);
        try (var files = Files.list(root.resolve("failed"))) { assertEquals(1, files.count()); }
    }

    @Test void broadPatternStillExcludesLockAndPartialFiles() throws Exception {
        var broad = new AccessLogBatchService(new BatchProperties(input, root.resolve("archive"), root.resolve("failed"),
                "*", "0 0 1 * * *", "Europe/Vienna", true, 1048576), new AccessLogXmlReader(), importer);
        Files.writeString(input.resolve("access-upload.part"), "not yet complete");
        assertEquals(0, broad.processAvailable());
        assertTrue(Files.exists(input.resolve(".import.lock")));
        assertTrue(Files.exists(input.resolve("access-upload.part")));
        verifyNoInteractions(importer);
    }
}
