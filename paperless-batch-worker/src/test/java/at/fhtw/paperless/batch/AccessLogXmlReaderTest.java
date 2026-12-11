package at.fhtw.paperless.batch;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

// Verifies XML validation, timestamp normalization and rejection of unsafe input.
class AccessLogXmlReaderTest {
    private final AccessLogXmlReader reader = new AccessLogXmlReader();
    static final String VALID = """
            <accessLogBatch source="portal" batchId="batch-1">
              <access eventId="event-1" timestamp="2026-12-10T10:00:00+01:00"
                documentReference="report" actor="demo" action="VIEW" outcome="SUCCESS"/>
            </accessLogBatch>
            """;

    @Test void parsesAndNormalizesOffset() {
        var result = read(VALID);
        assertEquals("portal", result.source());
        assertEquals(Instant.parse("2026-12-10T09:00:00Z"), result.entries().getFirst().occurredAt());
    }

    @Test void rejectsExternalEntities() {
        assertThrows(InvalidAccessLogException.class, () -> read(
                "<!DOCTYPE accessLogBatch [<!ENTITY xxe SYSTEM 'file:///etc/passwd'>]>" + VALID));
    }

    @Test void rejectsUnknownAction() {
        assertThrows(InvalidAccessLogException.class, () -> read(VALID.replace("VIEW", "DELETE")));
    }

    @Test void rejectsMissingTimezone() {
        assertThrows(InvalidAccessLogException.class, () -> read(VALID.replace("+01:00", "")));
    }

    @Test void rejectsDuplicateEventsWithinFile() {
        String entry = VALID.substring(VALID.indexOf("<access event"), VALID.indexOf("</accessLogBatch>"));
        assertThrows(InvalidAccessLogException.class,
                () -> read(VALID.replace("</accessLogBatch>", entry + "</accessLogBatch>")));
    }

    @Test void rejectsBlankActorAndEmptyBatch() {
        assertThrows(InvalidAccessLogException.class, () -> read(VALID.replace("actor=\"demo\"", "actor=\" \"")));
        assertThrows(InvalidAccessLogException.class, () -> read("<accessLogBatch source='portal' batchId='b'/>"));
    }

    private AccessLogBatch read(String xml) { return reader.read(xml.getBytes(StandardCharsets.UTF_8)); }
}
