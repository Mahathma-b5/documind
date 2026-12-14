export type DocumentSummary = {
  id: string;
  filename: string;
  contentType: string;
  sizeBytes: number;
  status: "PROCESSING" | "READY" | "FAILED";
  errorMessage: string | null;
  pageCount: number | null;
  chunkCount: number;
  createdAt: string;
};

export const statusLabel: Record<DocumentSummary["status"], string> = {
  PROCESSING: "Processing",
  READY: "Ready",
  FAILED: "Failed",
};
