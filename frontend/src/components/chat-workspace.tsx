"use client";

import { useState, type FormEvent } from "react";

import { MessageBody } from "@/components/message-body";
import { Button } from "@/components/ui/button";
import type { Citation, ConversationMessage, ConversationSummary } from "@/lib/chat";
import type { DocumentSummary } from "@/lib/documents";

export function ChatWorkspace({
  conversations,
  activeId,
  messages,
  documents,
  selectedDocumentIds,
  loading,
  sending,
  error,
  onNew,
  onSelect,
  onDelete,
  onToggleDocument,
  onSend,
  onStop,
}: {
  conversations: ConversationSummary[];
  activeId: string | null;
  messages: ConversationMessage[];
  documents: DocumentSummary[];
  selectedDocumentIds: string[];
  loading: boolean;
  sending: boolean;
  error: string | null;
  onNew: () => void;
  onSelect: (id: string) => void;
  onDelete: (id: string) => void;
  onToggleDocument: (id: string) => void;
  onSend: (question: string) => void;
  onStop: () => void;
}) {
  const [draft, setDraft] = useState("");
  const [citation, setCitation] = useState<Citation | null>(null);
  const ready = documents.filter((document) => document.status === "READY");

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const question = draft.trim();
    if (!question || sending) {
      return;
    }
    setDraft("");
    onSend(question);
  }

  return (
    <div className="flex min-h-[70vh] flex-col gap-4 md:flex-row">
      <aside className="flex w-full shrink-0 flex-col gap-3 rounded-lg border border-border p-3 md:w-64" aria-label="Conversations">
        <Button type="button" variant="outline" onClick={onNew}>
          New chat
        </Button>
        {conversations.length === 0 ? (
          <p className="text-sm text-muted-foreground">No conversations yet.</p>
        ) : (
          <ul className="flex max-h-48 flex-col gap-1 overflow-auto md:max-h-none">
            {conversations.map((conversation) => (
              <li key={conversation.id} className="flex items-center gap-1">
                <button
                  type="button"
                  className={`min-w-0 flex-1 truncate rounded-md px-2 py-1 text-left text-sm focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50 ${
                    conversation.id === activeId ? "bg-muted font-medium" : "hover:bg-muted"
                  }`}
                  aria-current={conversation.id === activeId ? "true" : undefined}
                  onClick={() => onSelect(conversation.id)}
                >
                  {conversation.title}
                </button>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  aria-label={`Delete ${conversation.title}`}
                  onClick={() => onDelete(conversation.id)}
                >
                  Delete
                </Button>
              </li>
            ))}
          </ul>
        )}
        <fieldset className="border-t border-border pt-3">
          <legend className="mb-2 text-sm font-medium">Limit to documents</legend>
          {ready.length === 0 ? (
            <p className="text-sm text-muted-foreground">No ready documents.</p>
          ) : (
            <ul className="flex max-h-40 flex-col gap-1 overflow-auto">
              {ready.map((document) => (
                <li key={document.id}>
                  <label className="flex items-center gap-2 text-sm">
                    <input
                      type="checkbox"
                      checked={selectedDocumentIds.includes(document.id)}
                      onChange={() => onToggleDocument(document.id)}
                    />
                    <span className="truncate">{document.filename}</span>
                  </label>
                </li>
              ))}
            </ul>
          )}
        </fieldset>
      </aside>

      <section className="flex min-w-0 flex-1 flex-col gap-3" aria-label="Chat">
        <div
          className="flex flex-1 flex-col gap-3 rounded-lg border border-border p-4"
          aria-live="polite"
          aria-relevant="additions text"
        >
          {loading ? <p className="text-sm text-muted-foreground">Loading conversation...</p> : null}
          {!loading && messages.length === 0 ? (
            <p className="text-sm text-muted-foreground">Ask a question about your documents.</p>
          ) : null}
          {messages.map((message) => (
            <article
              key={message.id}
              className={`max-w-[90%] rounded-lg px-3 py-2 text-sm ${
                message.role === "USER" ? "ml-auto bg-primary text-primary-foreground" : "bg-muted"
              }`}
            >
              <p className="mb-1 text-xs opacity-70">{message.role === "USER" ? "You" : "DocuMind"}</p>
              <MessageBody content={message.content} citations={message.citations} onOpenCitation={setCitation} />
            </article>
          ))}
          {sending ? <p className="text-sm text-muted-foreground">Working on an answer...</p> : null}
        </div>
        {error ? (
          <p role="alert" className="text-sm text-destructive">
            {error}
          </p>
        ) : null}
        {citation ? (
          <aside className="rounded-lg border border-border p-4" aria-label="Citation">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h3 className="text-sm font-medium">{citation.documentName}</h3>
                <p className="text-xs text-muted-foreground">Page {citation.pageNumber}</p>
              </div>
              <Button type="button" variant="ghost" size="sm" onClick={() => setCitation(null)}>
                Close
              </Button>
            </div>
            <p className="mt-2 whitespace-pre-wrap text-sm">{citation.snippet}</p>
          </aside>
        ) : null}
        <form aria-label="Ask a question" className="flex flex-col gap-2 sm:flex-row" onSubmit={submit}>
          <label className="sr-only" htmlFor="question">
            Question
          </label>
          <textarea
            id="question"
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === "Enter" && !event.shiftKey) {
                event.preventDefault();
                event.currentTarget.form?.requestSubmit();
              }
            }}
            rows={2}
            className="min-w-0 flex-1 rounded-lg border border-input bg-background px-3 py-2 text-sm focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
            placeholder="Ask about your documents"
          />
          {sending ? (
            <Button type="button" onClick={onStop}>
              Stop
            </Button>
          ) : (
            <Button type="submit" disabled={draft.trim().length === 0}>
              Send
            </Button>
          )}
        </form>
      </section>
    </div>
  );
}
