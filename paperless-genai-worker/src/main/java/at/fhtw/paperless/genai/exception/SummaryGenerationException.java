package at.fhtw.paperless.genai.exception;

public class SummaryGenerationException extends RuntimeException {
    private final String code;
    public SummaryGenerationException(String code) { super(code); this.code = code; }
    public String code() { return code; }
}
