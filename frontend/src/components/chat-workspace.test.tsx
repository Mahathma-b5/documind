import "@testing-library/jest-dom/vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { ChatWorkspace } from "./chat-workspace";
import type { Citation, ConversationMessage } from "@/lib/chat";

const citation: Citation = {
  index: 1,
  documentId: "doc-1",
  documentName: "notes.txt",
  pageNumber: 2,
  snippet: "The secret color is ultramarine.",
  score: 0.8,
};

const handlers = {
  onNew: vi.fn(),
  onSelect: vi.fn(),
  onDelete: vi.fn(),
  onToggleDocument: vi.fn(),
  onSend: vi.fn(),
  onStop: vi.fn(),
};

function message(overrides: Partial<ConversationMessage> & Pick<ConversationMessage, "id" | "role" | "content">): ConversationMessage {
  return {
    citations: [],
    latencyMs: null,
    createdAt: "2026-12-13T00:00:00Z",
    ...overrides,
  };
}

function renderWorkspace(overrides: Partial<Parameters<typeof ChatWorkspace>[0]> = {}) {
  return render(
    <ChatWorkspace
      conversations={[]}
      activeId={null}
      messages={[]}
      documents={[]}
      selectedDocumentIds={[]}
      loading={false}
      sending={false}
      error={null}
      {...handlers}
      {...overrides}
    />,
  );
}

describe("ChatWorkspace", () => {
  it("renders message text without interpreting HTML", () => {
    renderWorkspace({
      messages: [
        message({ id: "u", role: "USER", content: "What color?" }),
        message({
          id: "a",
          role: "ASSISTANT",
          content: 'According to [1], <img alt="evil" src="x">',
          citations: [citation],
        }),
      ],
    });

    expect(screen.getByText("What color?")).toBeInTheDocument();
    expect(screen.getByText(/img alt/)).toBeInTheDocument();
    expect(screen.queryByRole("img")).not.toBeInTheDocument();
  });

  it("opens the citation panel from a marker chip", () => {
    renderWorkspace({
      messages: [
        message({
          id: "a",
          role: "ASSISTANT",
          content: "According to [1], the color is ultramarine.",
          citations: [citation],
        }),
      ],
    });

    fireEvent.click(screen.getByRole("button", { name: /Citation 1, notes.txt, page 2/ }));
    expect(screen.getByRole("complementary", { name: "Citation" })).toHaveTextContent("notes.txt");
    expect(screen.getByRole("complementary", { name: "Citation" })).toHaveTextContent("Page 2");
    expect(screen.getByRole("complementary", { name: "Citation" })).toHaveTextContent("ultramarine");
  });

  it("shows the empty state and an error", () => {
    const { rerender } = renderWorkspace();
    expect(screen.getByText("Ask a question about your documents.")).toBeInTheDocument();
    expect(screen.getByText("No conversations yet.")).toBeInTheDocument();

    rerender(
      <ChatWorkspace
        conversations={[]}
        activeId={null}
        messages={[]}
        documents={[]}
        selectedDocumentIds={[]}
        loading={false}
        sending={false}
        error="Could not send that question."
        {...handlers}
      />,
    );
    expect(screen.getByRole("alert")).toHaveTextContent("Could not send that question.");
  });
});
