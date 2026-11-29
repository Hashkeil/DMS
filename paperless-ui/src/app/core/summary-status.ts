export function summaryStatusText(status: string | null | undefined): string {
  switch (status) {
    case 'PENDING': return 'OCR and AI summarization are running. This view refreshes automatically.';
    case 'READY': return 'AI-generated summary — check important information against the original PDF.';
    case 'FAILED': return 'The summary could not be generated. Check the worker logs and configuration.';
    case 'SKIPPED': return 'No summary is available: no readable text or no PDF upload.';
    default: return 'This older document has no summary. Upload the PDF again to generate one.';
  }
}
