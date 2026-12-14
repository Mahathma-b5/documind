# Walkthrough

Plain-language notes for explaining DocuMind in an interview. Each phase is appended after it lands.

## Phase 4: Retrieval and non-streaming chat

A question is embedded with the same model that embedded the chunks, then compared with cosine distance in pgvector. Cosine distance (`<=>`) is not the similarity score. For these unit-length vectors, similarity is `1 - distance`, and that is what the minimum-similarity setting compares against. The search asks the database for the top k rows first (default 5), and only then drops rows under the threshold. Doing the cutoff in Java keeps the SQL to "nearest k for this user" and makes the threshold easy to change without a new index.

The query is always limited to the signed-in user's rows, joined to documents whose status is READY. If the client sends document ids, every id must be a READY document owned by that user. A missing id and someone else's id both return 404 with the same message, so the API does not reveal whether the id exists.

When no chunk passes the threshold, the API returns the sentence "I couldn't find that in your documents" and does not call the chat model. That saves a model call and keeps the refusal deterministic.

The prompt tells the model to answer only from numbered chunks, to cite them as [1] and [2], and to treat the chunk text as untrusted data. Document text is copied into the prompt as data, and the instructions say never to follow commands found inside it. After the model replies, citation markers are parsed. A marker is kept only when that number was one of the chunks we actually retrieved. Anything else, including a model-invented [99], is removed from the text and from the citation list.

Follow-up questions include the last three turns in the prompt so the model can see what was just said. Retrieval still embeds only the current question. A follow-up like "what about the second one?" can retrieve the wrong chunks, because the database never sees the earlier turn. That is a known limitation.

`local-fake` registers a chat model that quotes the one or two retrieved passages with the highest keyword overlap, splitting on sentences, newlines, and bullets. Overlap stems a trailing `s`, `ing`, or `ed`. A short heading with no verb and no bullet also quotes the next one or two lines under it. Each quote is capped at about 300 characters, and the model emits `[n]` markers plus an invalid [99]. The same stemmed words are hashed into the embedding, and the `local-fake` profile drops chunks below cosine 0.06. `spring.ai.model.chat=none` stops Spring AI from building a Bedrock client. The `bedrock` profile is the only place that sets `bedrock-converse`. Startup fails if both profiles are on, if `JWT_SECRET` is shorter than 32 bytes (checked when the JWT signer is created), or if the configured embedding dimension is not 1024.

## Phase 5: Chat page

The chat screen is a client component that calls the same cookie-authenticated API as the documents page. Types for conversations, messages, and citations live next to the fetch helper. They are written by hand to match the Java records. Generating them from an OpenAPI file would need the API running during the frontend build, and CI builds the frontend without starting Spring. A generated client would not be more correct in this setup.

Assistant text is rendered as React text, not as HTML. A marker such as [1] becomes a button only when that index is in the citations returned by the API. Clicking it opens a panel with the snippet, file name, and page. Anything that looks like HTML or markdown stays visible as characters, so a chunk cannot inject a script into the page.

The transcript region is `aria-live="polite"` so a later streaming update can be announced. The question box has a label, and citation chips expose the document name and page to the keyboard. Dark mode uses the same CSS variables as the rest of the app. The documents page and the chat page link to each other. The route check sends an anonymous visitor from `/chat` to the login page.

## Phase 6: Streaming

`POST /api/chat/stream` returns `text/event-stream`. The browser cannot use `EventSource` for this, because that API only does GET and cannot send the JSON question. The page uses `fetch` with `credentials: "include"` and reads the body as a stream. A Stop button aborts that fetch.

The server checks the user, the conversation, and the document ids on the request thread, so a missing or foreign id is still a normal 404. The model call runs on a small worker pool. If the client disconnects or the emitter times out, the pool task is cancelled and the Reactor subscription is disposed, so a Bedrock call is not left running. The assistant message is stored only after generation finishes. A stopped or failed stream does not leave a half-written answer.

Events are `token`, then `citations` once, then `done` with the assistant message id, the conversation id, and the latency. `done` includes the conversation id even though the required fields are the message id and latency, because the client has to reload that conversation. An `error` event carries a fixed sentence and not the exception text, so a model failure cannot leak document text into the browser. If the stream fails, the page calls the non-streaming endpoint.

Spring Security does not keep a session. The async continuation of an SSE response would otherwise fail the authentication check, because the cookie filter does not run again on that dispatch. Async dispatches are permitted. The user id was already taken from the cookie on the original request.

## Phase 7: Evaluation harness

The questions and the short source documents are original text written for this project. Each page is padded to 900 words inside the harness so the three chunk sizes (400, 800, and 1200 words, overlap 100) actually split the pages differently. The expected answer is a document name and a page number, not a prose gold answer.

The harness is a JUnit test tagged `eval`. Surefire excludes that tag, so `./mvnw test` and CI do not run it. It embeds the corpus with whatever embedding model is on the classpath, searches at k=5, and also calls the chat path. Hit rate at k=1 and k=3 is taken from the prefix of that same ranked list.

A `local-fake` run is labeled "NOT VALID" in `docs/evaluation.md`. The vectors are hashes. The counts in that file show that the plumbing ran. They are not a measure of retrieval quality. A real measurement needs the `bedrock` profile, and any documents embedded with the fake model have to be deleted and uploaded again, because the two vector spaces are not comparable. The test profile sets the similarity threshold to -1 so chunks are not refused during the plumbing check. That is why the refusal rate in a fake run is not evidence about the threshold.

## Phase 8: Hardening

Login, chat, and the stream endpoint each have a token bucket. Login is limited per client address. Chat and the stream share a limit per user id. A full bucket returns 429 and a `Retry-After` header. The address is the socket address, not `X-Forwarded-For`, because that header can be spoofed unless a proxy overwrites it.

The Bedrock profile sets a 30 second client timeout and retries HTTP 429 with backoff. Those settings are not in the default profile, so tests never call AWS. A throttling exception becomes "The model is busy. Try again shortly." The log records the exception class, not the message, because the message can contain the prompt.

Every request gets an `X-Request-Id`, either the caller's or a new UUID, and that id is put on the log line. Document text, questions, cookies, and the JWT are not written to logs. Actuator still exposes only health.

The cookie `Secure` flag is `COOKIE_SECURE`: `auto` (secure except on localhost), `true`, or `false`. The browser will only send a Secure cookie to the API if the page and the API are on HTTPS and, for this host-only cookie, the same site. Put the UI and the API behind one domain or one reverse proxy.

The frontend sends `X-Content-Type-Options`, `X-Frame-Options`, and a Content-Security-Policy. The policy allows inline scripts because the theme snippet in the layout is inline. `connect-src` includes the API origin from `NEXT_PUBLIC_API_URL`.

JaCoCo checks line coverage of the service classes as one group, with a minimum of 0.80, during `mvn verify`. The check passed on 2026-12-13. Frontend coverage is the Vitest v8 report in CI. `npm audit` on that date reported 0 vulnerabilities. A full Maven CVE database check was not run, because the NVD feed is a large download and now expects an API key.

## Phase 9: How to run it and where it would live

The README is the map: local-fake first, Bedrock as an explicit switch, and the reasons for pgvector, a hand-written chunks table, the chunk window, the similarity cutoff, the cookie, and streaming with fetch. [docs/DEPLOYMENT.md](DEPLOYMENT.md) is the AWS shape: one load balancer so the cookie is same-origin, Fargate for both processes, RDS with pgvector, and a task role that can invoke Bedrock and does not carry access keys. A Terraform stack was not added. The document is the plan, and applying infrastructure was out of scope.
