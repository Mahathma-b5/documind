# Walkthrough

Plain-language notes for explaining DocuMind in an interview. Each phase is appended after it lands.

## Phase 4: Retrieval and non-streaming chat

A question is embedded with the same model that embedded the chunks, then compared with cosine distance in pgvector. Cosine distance (`<=>`) is not the similarity score. For these unit-length vectors, similarity is `1 - distance`, and that is what the minimum-similarity setting compares against. The search asks the database for the top k rows first (default 5), and only then drops rows under the threshold. Doing the cutoff in Java keeps the SQL to "nearest k for this user" and makes the threshold easy to change without a new index.

The query is always limited to the signed-in user's rows, joined to documents whose status is READY. If the client sends document ids, every id must be a READY document owned by that user. A missing id and someone else's id both return 404 with the same message, so the API does not reveal whether the id exists.

When no chunk passes the threshold, the API returns the sentence "I couldn't find that in your documents" and does not call the chat model. That saves a model call and keeps the refusal deterministic.

The prompt tells the model to answer only from numbered chunks, to cite them as [1] and [2], and to treat the chunk text as untrusted data. Document text is copied into the prompt as data, and the instructions say never to follow commands found inside it. After the model replies, citation markers are parsed. A marker is kept only when that number was one of the chunks we actually retrieved. Anything else, including a model-invented [99], is removed from the text and from the citation list.

Follow-up questions include the last three turns in the prompt so the model can see what was just said. Retrieval still embeds only the current question. A follow-up like "what about the second one?" can retrieve the wrong chunks, because the database never sees the earlier turn. That is a known limitation.

`local-fake` registers a chat model that quotes the top chunk and emits [1] plus an invalid [99]. `spring.ai.model.chat=none` stops Spring AI from building a Bedrock client. The `bedrock` profile is the only place that sets `bedrock-converse`. Startup fails if both profiles are on, if `JWT_SECRET` is shorter than 32 bytes (checked when the JWT signer is created), or if the configured embedding dimension is not 1024.

## Phase 5: Chat page

The chat screen is a client component that calls the same cookie-authenticated API as the documents page. Types for conversations, messages, and citations live next to the fetch helper. They are written by hand to match the Java records. Generating them from an OpenAPI file would need the API running during the frontend build, and CI builds the frontend without starting Spring. A generated client would not be more correct in this setup.

Assistant text is rendered as React text, not as HTML. A marker such as [1] becomes a button only when that index is in the citations returned by the API. Clicking it opens a panel with the snippet, file name, and page. Anything that looks like HTML or markdown stays visible as characters, so a chunk cannot inject a script into the page.

The transcript region is `aria-live="polite"` so a later streaming update can be announced. The question box has a label, and citation chips expose the document name and page to the keyboard. Dark mode uses the same CSS variables as the rest of the app. The documents page and the chat page link to each other. The route check sends an anonymous visitor from `/chat` to the login page.

## Phase 6: Streaming

`POST /api/chat/stream` returns `text/event-stream`. The browser cannot use `EventSource` for this, because that API only does GET and cannot send the JSON question. The page uses `fetch` with `credentials: "include"` and reads the body as a stream. A Stop button aborts that fetch.

The server checks the user, the conversation, and the document ids on the request thread, so a missing or foreign id is still a normal 404. The model call runs on a small worker pool. If the client disconnects or the emitter times out, the pool task is cancelled and the Reactor subscription is disposed, so a Bedrock call is not left running. The assistant message is stored only after generation finishes. A stopped or failed stream does not leave a half-written answer.

Events are `token`, then `citations` once, then `done` with the assistant message id, the conversation id, and the latency. `done` includes the conversation id even though the required fields are the message id and latency, because the client has to reload that conversation. An `error` event carries a fixed sentence and not the exception text, so a model failure cannot leak document text into the browser. If the stream fails, the page calls the non-streaming endpoint.

Spring Security does not keep a session. The async continuation of an SSE response would otherwise fail the authentication check, because the cookie filter does not run again on that dispatch. Async dispatches are permitted. The user id was already taken from the cookie on the original request.
