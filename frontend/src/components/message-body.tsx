import type { ReactNode } from "react";

import type { Citation } from "@/lib/chat";

const MARKER = /\[(\d+)]/g;

export function MessageBody({
  content,
  citations,
  onOpenCitation,
}: {
  content: string;
  citations: Citation[];
  onOpenCitation: (citation: Citation) => void;
}) {
  const byIndex = new Map(citations.map((citation) => [citation.index, citation]));
  const nodes: ReactNode[] = [];
  let cursor = 0;
  let key = 0;
  for (const match of content.matchAll(MARKER)) {
    const start = match.index ?? 0;
    if (start > cursor) {
      nodes.push(<span key={key}>{content.slice(cursor, start)}</span>);
      key += 1;
    }
    const index = Number(match[1]);
    const citation = byIndex.get(index);
    if (citation) {
      nodes.push(
        <button
          key={key}
          type="button"
          className="mx-0.5 inline-flex rounded-full border border-border bg-muted px-1.5 text-xs font-medium focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
          onClick={() => onOpenCitation(citation)}
          aria-label={`Citation ${index}, ${citation.documentName}, page ${citation.pageNumber}`}
        >
          [{index}]
        </button>,
      );
    } else {
      nodes.push(<span key={key}>{match[0]}</span>);
    }
    key += 1;
    cursor = start + match[0].length;
  }
  if (cursor < content.length) {
    nodes.push(<span key={key}>{content.slice(cursor)}</span>);
  }
  return <p className="whitespace-pre-wrap break-words">{nodes}</p>;
}
