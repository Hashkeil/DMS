package at.fhtw.paperless.genai.service;

public interface DocumentSummarizer {
    String summarize(String text);
    String model();
}
