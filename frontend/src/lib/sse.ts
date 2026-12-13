import { apiBaseUrl } from "@/lib/api-base";
import type { ChatQuestion, Citation } from "@/lib/chat";

export type StreamEvent =
  | { type: "token"; text: string }
  | { type: "citations"; citations: Citation[] }
  | { type: "done"; messageId: string; conversationId: string; latencyMs: number }
  | { type: "error"; message: string };

export function consumeSse(buffer: string): { events: StreamEvent[]; rest: string } {
  const blocks = buffer.split(/\n\n/);
  const rest = blocks.pop() ?? "";
  const events: StreamEvent[] = [];
  for (const block of blocks) {
    const event = parseBlock(block);
    if (event) {
      events.push(event);
    }
  }
  return { events, rest };
}

function parseBlock(block: string): StreamEvent | null {
  let name = "message";
  const data: string[] = [];
  for (const line of block.split(/\n/)) {
    if (line.startsWith("event:")) {
      name = line.slice("event:".length).trim();
    } else if (line.startsWith("data:")) {
      data.push(line.slice("data:".length).trim());
    }
  }
  if (data.length === 0) {
    return null;
  }
  const payload: unknown = JSON.parse(data.join("\n"));
  if (name === "token" && isRecord(payload) && typeof payload.text === "string") {
    return { type: "token", text: payload.text };
  }
  if (name === "citations" && Array.isArray(payload)) {
    return { type: "citations", citations: payload as Citation[] };
  }
  if (
    name === "done" &&
    isRecord(payload) &&
    typeof payload.messageId === "string" &&
    typeof payload.conversationId === "string" &&
    typeof payload.latencyMs === "number"
  ) {
    return {
      type: "done",
      messageId: payload.messageId,
      conversationId: payload.conversationId,
      latencyMs: payload.latencyMs,
    };
  }
  if (name === "error" && isRecord(payload) && typeof payload.message === "string") {
    return { type: "error", message: payload.message };
  }
  return null;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return value != null && typeof value === "object";
}

export async function readChatStream(
  body: ChatQuestion,
  signal: AbortSignal,
  onEvent: (event: StreamEvent) => void,
): Promise<void> {
  const response = await fetch(`${apiBaseUrl}/api/chat/stream`, {
    method: "POST",
    credentials: "include",
    headers: { "Content-Type": "application/json", Accept: "text/event-stream" },
    body: JSON.stringify(body),
    signal,
  });
  if (!response.ok || response.body == null) {
    throw new Error("Stream failed");
  }
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let pending = "";
  while (true) {
    const chunk = await reader.read();
    if (chunk.done) {
      break;
    }
    pending += decoder.decode(chunk.value, { stream: true });
    const parsed = consumeSse(pending);
    pending = parsed.rest;
    for (const event of parsed.events) {
      onEvent(event);
      if (event.type === "error") {
        throw new Error(event.message);
      }
    }
  }
  if (pending.trim().length > 0) {
    const parsed = consumeSse(`${pending}\n\n`);
    for (const event of parsed.events) {
      onEvent(event);
      if (event.type === "error") {
        throw new Error(event.message);
      }
    }
  }
}
