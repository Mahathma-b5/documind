import { describe, expect, it } from "vitest";

import { consumeSse } from "./sse";

describe("consumeSse", () => {
  it("parses token, citations, and done in order and keeps a partial block", () => {
    const chunk = [
      'event:token',
      'data:{"text":"Hello "}',
      "",
      "event:citations",
      'data:[{"index":1,"documentId":"d","documentName":"n.txt","pageNumber":2,"snippet":"Hello","score":0.5}]',
      "",
      "event:done",
      'data:{"messageId":"m-1","conversationId":"c-1","latencyMs":12}',
      "",
      "event:token",
      'data:{"text":"par',
    ].join("\n");

    const parsed = consumeSse(chunk);
    expect(parsed.events.map((event) => event.type)).toEqual(["token", "citations", "done"]);
    expect(parsed.events[0]).toMatchObject({ text: "Hello " });
    expect(parsed.events[2]).toMatchObject({ messageId: "m-1", conversationId: "c-1", latencyMs: 12 });
    expect(parsed.rest).toContain("par");
  });

  it("parses an error event", () => {
    const parsed = consumeSse('event:error\ndata:{"message":"Could not finish the answer."}\n\n');
    expect(parsed.events).toEqual([{ type: "error", message: "Could not finish the answer." }]);
  });
});
