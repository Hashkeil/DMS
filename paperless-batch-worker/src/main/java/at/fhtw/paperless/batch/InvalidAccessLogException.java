package at.fhtw.paperless.batch;

// Identifies permanent input errors that should be quarantined rather than retried.
public class InvalidAccessLogException extends RuntimeException {
    public InvalidAccessLogException(String message) { super(message); }
    public InvalidAccessLogException(String message, Throwable cause) { super(message, cause); }
}
