"use client";

import { useCallback, useEffect, useState, type DragEvent } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";

import { AppHeading } from "@/components/app-heading";
import { DocumentList } from "@/components/document-list";
import { Button } from "@/components/ui/button";
import { api, ApiClientError, type User } from "@/lib/api";
import type { DocumentSummary } from "@/lib/documents";

const POLL_MS = 3000;

export default function DocumentsPage() {
  const router = useRouter();
  const [email, setEmail] = useState<string | null>(null);
  const [documents, setDocuments] = useState<DocumentSummary[]>([]);
  const [listError, setListError] = useState<string | null>(null);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);
  const [dragging, setDragging] = useState(false);
  const [pendingDeleteId, setPendingDeleteId] = useState<string | null>(null);
  const [loggingOut, setLoggingOut] = useState(false);
  const processing = documents.some((document) => document.status === "PROCESSING");

  const loadDocuments = useCallback(async () => {
    const next = await api<DocumentSummary[]>("/api/documents");
    setDocuments(next);
    setListError(null);
  }, []);

  useEffect(() => {
    let cancelled = false;
    api<User>("/api/auth/me")
      .then((user) => {
        if (!cancelled) {
          setEmail(user.email);
        }
      })
      .catch((caught: unknown) => {
        if (!cancelled && caught instanceof ApiClientError && caught.status === 401) {
          router.replace("/login");
        }
      });
    return () => {
      cancelled = true;
    };
  }, [router]);

  useEffect(() => {
    let cancelled = false;
    async function load() {
      try {
        const next = await api<DocumentSummary[]>("/api/documents");
        if (!cancelled) {
          setDocuments(next);
          setListError(null);
        }
      } catch (caught) {
        if (cancelled) {
          return;
        }
        if (caught instanceof ApiClientError && caught.status === 401) {
          router.replace("/login");
          return;
        }
        setListError(caught instanceof Error ? caught.message : "Could not load documents.");
      }
    }
    load();
    if (!processing) {
      return () => {
        cancelled = true;
      };
    }
    const timer = setInterval(load, POLL_MS);
    return () => {
      cancelled = true;
      clearInterval(timer);
    };
  }, [processing, router]);

  async function upload(file: File) {
    setUploadError(null);
    setUploading(true);
    try {
      const body = new FormData();
      body.append("file", file);
      await api("/api/documents", { method: "POST", body });
      await loadDocuments();
    } catch (caught) {
      setUploadError(caught instanceof Error ? caught.message : "Could not upload that file.");
    } finally {
      setUploading(false);
    }
  }

  function onDrop(event: DragEvent<HTMLLabelElement>) {
    event.preventDefault();
    setDragging(false);
    const file = event.dataTransfer.files[0];
    if (file) {
      void upload(file);
    }
  }

  async function confirmDelete(id: string) {
    setUploadError(null);
    try {
      await api(`/api/documents/${id}`, { method: "DELETE" });
      setPendingDeleteId(null);
      await loadDocuments();
    } catch (caught) {
      setUploadError(caught instanceof Error ? caught.message : "Could not delete that document.");
    }
  }

  async function logout() {
    setLoggingOut(true);
    try {
      await api("/api/auth/logout", { method: "POST" });
      router.push("/login");
      router.refresh();
    } catch (caught) {
      setUploadError(caught instanceof Error ? caught.message : "Could not log out.");
      setLoggingOut(false);
    }
  }

  return (
    <main className="mx-auto flex w-full max-w-2xl flex-1 flex-col gap-6 px-6 py-16">
      <div className="flex items-start justify-between gap-4">
        <div>
          <AppHeading />
          <h2 className="mt-2 text-lg font-medium">Documents</h2>
          <nav aria-label="Primary" className="mt-2 flex gap-4 text-sm">
            <Link href="/documents" aria-current="page" className="font-medium">
              Documents
            </Link>
            <Link href="/chat" className="underline-offset-4 hover:underline">
              Chat
            </Link>
          </nav>
          {email ? <p className="mt-1 text-sm text-muted-foreground">Signed in as {email}</p> : null}
        </div>
        <Button type="button" variant="outline" onClick={logout} disabled={loggingOut}>
          {loggingOut ? "Logging out..." : "Log out"}
        </Button>
      </div>

      <label
        className={`flex cursor-pointer flex-col items-center gap-2 rounded-lg border border-dashed px-4 py-8 text-center text-sm ${
          dragging ? "border-primary bg-muted" : "border-border"
        }`}
        onDragOver={(event) => {
          event.preventDefault();
          setDragging(true);
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={onDrop}
      >
        <span>{uploading ? "Uploading..." : "Drop a PDF, text, or Markdown file here"}</span>
        <span className="text-xs text-muted-foreground">20 MB maximum. The original file is not kept.</span>
        <input
          className="sr-only"
          type="file"
          accept=".pdf,.txt,.md,application/pdf,text/plain,text/markdown"
          disabled={uploading}
          onChange={(event) => {
            const file = event.target.files?.[0];
            if (file) {
              void upload(file);
            }
            event.target.value = "";
          }}
        />
      </label>
      {uploadError ? (
        <p role="alert" className="text-sm text-destructive">
          {uploadError}
        </p>
      ) : null}

      <DocumentList
        documents={documents}
        error={listError}
        pendingDeleteId={pendingDeleteId}
        onAskDelete={setPendingDeleteId}
        onConfirmDelete={(id) => {
          void confirmDelete(id);
        }}
        onCancelDelete={() => setPendingDeleteId(null)}
      />
    </main>
  );
}
