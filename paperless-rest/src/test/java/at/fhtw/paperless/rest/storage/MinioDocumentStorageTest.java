package at.fhtw.paperless.rest.storage;

import at.fhtw.paperless.rest.exception.InvalidDocumentException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MinioDocumentStorageTest {
    final S3Client s3 = mock(S3Client.class);
    final MinioDocumentStorage storage = new MinioDocumentStorage(s3, "documents");

    @Test void shortFileRejectedBeforeAccessingMinio() {
        assertThrows(InvalidDocumentException.class, () ->
                storage.store(new MockMultipartFile("file", new byte[]{1, 2})));
        verifyNoInteractions(s3);
    }

    @Test void uploadsEntirePdfIncludingHeaderUnderGeneratedKey() {
        byte[] pdf = "%PDF-1.4\nexample".getBytes();
        doAnswer(call -> {
            RequestBody body = call.getArgument(1);
            try (var in = body.contentStreamProvider().newStream()) { assertArrayEquals(pdf, in.readAllBytes()); }
            return null;
        }).when(s3).putObject(org.mockito.ArgumentMatchers.<Consumer<PutObjectRequest.Builder>>any(), any(RequestBody.class));
        String key = storage.store(new MockMultipartFile("file", "../sample.pdf", "application/pdf", pdf));
        assertTrue(key.matches("[0-9a-f-]{36}\\.pdf"));
        verify(s3).putObject(org.mockito.ArgumentMatchers.<Consumer<PutObjectRequest.Builder>>any(), any(RequestBody.class));
    }
}
