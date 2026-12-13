"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";

import { AppHeading } from "@/components/app-heading";
import { ChatWorkspace } from "@/components/chat-workspace";
import { Button } from "@/components/ui/button";
import { api, ApiClientError, type User } from "@/lib/api";
import type { ChatReply, ConversationDetail, ConversationMessage, ConversationSummary } from "@/lib/chat";
import { readChatStream } from "@/lib/sse";
import type { DocumentSummary } from "@/lib/documents";
import Link from "next/link";

export default function ChatPage() {
  const router = useRouter();
  const [email, setEmail] = useState<string | null>(null);
  const [conversations, setConversations] = useState<ConversationSummary[]>([]);
  const [documents, setDocuments] = useState<DocumentSummary[]>([]);
  const [activeId, setActiveId] = useState<string | null>(null);
  const [messages, setMessages] = useState<ConversationMessage[]>([]);
  const [selectedDocumentIds, setSelectedDocumentIds] = useState<string[]>([]);
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loggingOut, setLoggingOut] = useState(false);
  const [liveMessages, setLiveMessages] = useState<ConversationMessage[] | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  const fail = useCallback(
    (caught: unknown, fallback: string) => {
      if (caught instanceof ApiClientError && caught.status === 401) {
        router.replace("/login");
        return;
      }
      setError(caught instanceof Error ? caught.message : fallback);
    },
    [router],
  );

  useEffect(() => {
    let cancelled = false;
    async function load() {
      try {
        const [user, listed, docs] = await Promise.all([
          api<User>("/api/auth/me"),
          api<ConversationSummary[]>("/api/conversations"),
          api<DocumentSummary[]>("/api/documents"),
        ]);
        if (cancelled) {
          return;
        }
        setEmail(user.email);
        setConversations(listed);
        setDocuments(docs);
        setError(null);
      } catch (caught) {
        if (!cancelled) {
          fail(caught, "Could not load chat.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }
    void load();
    return () => {
      cancelled = true;
    };
  }, [fail]);

  async function selectConversation(id: string) {
    setActiveId(id);
    setLoading(true);
    setError(null);
    try {
      const detail = await api<ConversationDetail>(`/api/conversations/${id}`);
      setMessages(detail.messages);
    } catch (caught) {
      fail(caught, "Could not open that conversation.");
    } finally {
      setLoading(false);
    }
  }

  async function deleteConversation(id: string) {
    setError(null);
    try {
      await api(`/api/conversations/${id}`, { method: "DELETE" });
      setConversations((current) => current.filter((conversation) => conversation.id !== id));
      if (activeId === id) {
        setActiveId(null);
        setMessages([]);
      }
    } catch (caught) {
      fail(caught, "Could not delete that conversation.");
    }
  }

  function questionBody(question: string) {
    const body: { question: string; conversationId?: string; documentIds?: string[] } = { question };
    if (activeId) {
      body.conversationId = activeId;
    }
    if (selectedDocumentIds.length > 0) {
      body.documentIds = selectedDocumentIds;
    }
    return body;
  }

  async function loadReply(conversationId: string) {
    const detail = await api<ConversationDetail>(`/api/conversations/${conversationId}`);
    const listed = await api<ConversationSummary[]>("/api/conversations");
    setActiveId(conversationId);
    setMessages(detail.messages);
    setConversations(listed);
    setLiveMessages(null);
  }

  async function sendWithoutStream(question: string) {
    const reply = await api<ChatReply>("/api/chat", { method: "POST", body: JSON.stringify(questionBody(question)) });
    await loadReply(reply.conversationId);
  }

  async function send(question: string) {
    setSending(true);
    setError(null);
    const controller = new AbortController();
    abortRef.current = controller;
    const now = new Date().toISOString();
    setLiveMessages([
      ...messages,
      { id: "pending-user", role: "USER", content: question, citations: [], latencyMs: null, createdAt: now },
      { id: "pending-assistant", role: "ASSISTANT", content: "", citations: [], latencyMs: null, createdAt: now },
    ]);
    try {
      let conversationFromDone: string | null = null;
      await readChatStream(questionBody(question), controller.signal, (event) => {
        if (event.type === "token") {
          setLiveMessages((current) => {
            if (current == null) {
              return current;
            }
            return current.map((message) =>
              message.id === "pending-assistant" ? { ...message, content: message.content + event.text } : message,
            );
          });
        }
        if (event.type === "citations") {
          setLiveMessages((current) => {
            if (current == null) {
              return current;
            }
            return current.map((message) =>
              message.id === "pending-assistant" ? { ...message, citations: event.citations } : message,
            );
          });
        }
        if (event.type === "done") {
          conversationFromDone = event.conversationId;
        }
      });
      if (conversationFromDone == null) {
        throw new Error("Stream ended early");
      }
      await loadReply(conversationFromDone);
    } catch {
      if (controller.signal.aborted) {
        return;
      }
      setLiveMessages(null);
      try {
        await sendWithoutStream(question);
      } catch (fallback) {
        fail(fallback, "Could not send that question.");
      }
    } finally {
      setSending(false);
      abortRef.current = null;
    }
  }

  async function logout() {
    setLoggingOut(true);
    try {
      await api("/api/auth/logout", { method: "POST" });
      router.push("/login");
      router.refresh();
    } catch (caught) {
      fail(caught, "Could not log out.");
      setLoggingOut(false);
    }
  }

  return (
    <main className="mx-auto flex w-full max-w-5xl flex-1 flex-col gap-6 px-4 py-8 sm:px-6">
      <div className="flex items-start justify-between gap-4">
        <div>
          <AppHeading />
          <h2 className="mt-2 text-lg font-medium">Chat</h2>
          <nav aria-label="Primary" className="mt-2 flex gap-4 text-sm">
            <Link href="/documents" className="underline-offset-4 hover:underline">
              Documents
            </Link>
            <Link href="/chat" aria-current="page" className="font-medium">
              Chat
            </Link>
          </nav>
          {email ? <p className="mt-1 text-sm text-muted-foreground">Signed in as {email}</p> : null}
        </div>
        <Button type="button" variant="outline" onClick={logout} disabled={loggingOut}>
          {loggingOut ? "Logging out..." : "Log out"}
        </Button>
      </div>
      <ChatWorkspace
        conversations={conversations}
        activeId={activeId}
        messages={liveMessages ?? messages}
        documents={documents}
        selectedDocumentIds={selectedDocumentIds}
        loading={loading}
        sending={sending}
        error={error}
        onNew={() => {
          setActiveId(null);
          setMessages([]);
          setError(null);
        }}
        onSelect={(id) => {
          void selectConversation(id);
        }}
        onDelete={(id) => {
          void deleteConversation(id);
        }}
        onToggleDocument={(id) => {
          setSelectedDocumentIds((current) =>
            current.includes(id) ? current.filter((item) => item !== id) : [...current, id],
          );
        }}
        onSend={(question) => {
          void send(question);
        }}
        onStop={() => abortRef.current?.abort()}
      />
    </main>
  );
}
