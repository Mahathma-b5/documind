import "@testing-library/jest-dom/vitest";
import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { DocumentList } from "./document-list";
import type { DocumentSummary } from "@/lib/documents";

const handlers = {
  onAskDelete: vi.fn(),
  onConfirmDelete: vi.fn(),
  onCancelDelete: vi.fn(),
};

function document(overrides: Partial<DocumentSummary> & Pick<DocumentSummary, "id" | "filename" | "status">): DocumentSummary {
  return {
    contentType: "text/plain",
    sizeBytes: 12,
    errorMessage: null,
    pageCount: null,
    chunkCount: 0,
    createdAt: "2026-12-13T00:00:00Z",
    ...overrides,
  };
}

describe("DocumentList", () => {
  it("renders filenames and status badges", () => {
    render(
      <DocumentList
        documents={[
          document({ id: "1", filename: "notes.txt", status: "PROCESSING" }),
          document({ id: "2", filename: "paper.pdf", status: "READY", pageCount: 3, chunkCount: 2 }),
          document({
            id: "3",
            filename: "scan.pdf",
            status: "FAILED",
            errorMessage: "This PDF has no extractable text. Scanned documents are not supported.",
          }),
        ]}
        error={null}
        pendingDeleteId={null}
        {...handlers}
      />,
    );

    expect(screen.getByText("notes.txt")).toBeInTheDocument();
    expect(screen.getByText("Processing")).toBeInTheDocument();
    expect(screen.getByText("paper.pdf")).toBeInTheDocument();
    expect(screen.getByText("Ready")).toBeInTheDocument();
    expect(screen.getByText(/2 chunks/)).toBeInTheDocument();
    expect(screen.getAllByText(/0 chunks/)).toHaveLength(2);
    expect(screen.getByText("scan.pdf")).toBeInTheDocument();
    expect(screen.getByText("Failed")).toBeInTheDocument();
    expect(
      screen.getByText("This PDF has no extractable text. Scanned documents are not supported."),
    ).toBeInTheDocument();
  });

  it("shows an empty state and an error state", () => {
    const { rerender } = render(
      <DocumentList documents={[]} error={null} pendingDeleteId={null} {...handlers} />,
    );
    expect(screen.getByText("No documents yet.")).toBeInTheDocument();

    rerender(
      <DocumentList
        documents={[]}
        error="Could not load documents."
        pendingDeleteId={null}
        {...handlers}
      />,
    );
    expect(screen.getByRole("alert")).toHaveTextContent("Could not load documents.");
  });
});
