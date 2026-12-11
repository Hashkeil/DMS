package at.fhtw.paperless.batch;

import java.io.ByteArrayInputStream;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXParseException;

// Parses schema-validated XML with DTDs and external entities disabled.
@Component
public class AccessLogXmlReader {
    private final Schema schema;

    public AccessLogXmlReader() {
        try {
            var factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            schema = factory.newSchema(getClass().getResource("/access-logs.xsd"));
        } catch (Exception failure) {
            throw new IllegalStateException("Cannot load access-log schema", failure);
        }
    }

    public AccessLogBatch read(byte[] bytes) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setSchema(schema);
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new ErrorHandler() {
                public void warning(SAXParseException e) throws SAXParseException { throw e; }
                public void error(SAXParseException e) throws SAXParseException { throw e; }
                public void fatalError(SAXParseException e) throws SAXParseException { throw e; }
            });
            var root = builder.parse(new ByteArrayInputStream(bytes)).getDocumentElement();
            var entries = new ArrayList<AccessLogBatch.Entry>();
            var ids = new HashSet<String>();
            var nodes = root.getElementsByTagName("access");
            for (int i = 0; i < nodes.getLength(); i++) {
                var element = (Element) nodes.item(i);
                String eventId = required(element, "eventId");
                if (!ids.add(eventId)) throw new InvalidAccessLogException("Duplicate eventId within file");
                entries.add(new AccessLogBatch.Entry(eventId,
                        OffsetDateTime.parse(element.getAttribute("timestamp")).toInstant(),
                        required(element, "documentReference"), required(element, "actor"),
                        element.getAttribute("action"), element.getAttribute("outcome")));
            }
            return new AccessLogBatch(required(root, "source"), required(root, "batchId"), entries);
        } catch (InvalidAccessLogException invalid) {
            throw invalid;
        } catch (Exception invalid) {
            throw new InvalidAccessLogException("XML does not match the access-log format", invalid);
        }
    }

    private static String required(Element element, String name) {
        String value = element.getAttribute(name);
        if (value.isBlank() || !value.equals(value.trim())) {
            throw new InvalidAccessLogException("Blank or padded field: " + name);
        }
        return value;
    }
}
