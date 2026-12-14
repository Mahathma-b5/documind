# DocuMind

DocuMind answers questions about documents you upload. The answer is written from retrieved chunks of those documents, and each citation points at a file and a page.

The repository is a Next.js UI and a Spring Boot API. PostgreSQL stores users, documents, chunks, and 1024-dimension embeddings with pgvector. The default profile, `local-fake`, never calls AWS. Amazon Bedrock is used only when `SPRING_PROFILES_ACTIVE=bedrock`.

![Demo](docs/demo.gif)

Demo GIF: not recorded yet.

Live app: not deployed yet.

## Architecture

```mermaid
flowchart LR
  browser[Browser]
  alb[Load balancer]
  web[Next.js]
  api[Spring Boot API]
  db[(Postgres and pgvector)]
  bedrock[Amazon Bedrock]

  browser --> alb
  alb --> web
  alb --> api
  api --> db
  api --> bedrock
```

Locally there is no load balancer. The browser talks to Next.js on port 3000 and to the API on port 8080. The cookie is host-only, so both ports on `localhost` share it. In production the UI and the API should be one origin. See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).

## Quick start (`local-fake`)

You need Java 21 (or a newer JDK that compiles `--release 21`), Node.js 22, and Docker.

```bash
cp .env.example .env
docker compose up --build
```

The UI is at http://localhost:3000 and the API is at http://localhost:8080. Sign up, upload a PDF, text, or Markdown file, and ask a question on the Chat page. Embeddings and answers are computed in-process. Nothing calls AWS.

`local-fake` does not call a language model. Its chat stand-in splits retrieved chunks on sentence punctuation, newlines, and the bullet characters `•`, `-`, and `*`. Overlap ignores stopwords and strips a trailing `s`, `ing`, or `ed`, so `project` matches `projects`. It quotes the one or two passages with the highest overlap and cites them as `[n]`. When that best passage is only a short heading, with no verb and no bullet, it also quotes the next one or two lines under the heading. Each quote is capped at about 300 characters around the matching keywords. It also emits a bogus `[99]` marker that the API drops. The embedder hashes those same stemmed words. `local-fake` keeps a chunk only when cosine similarity is at least 0.06, so a question that shares no stemmed word is refused. Delete a file that was uploaded before this stemming change and upload it again. Stored vectors are not recomputed. The documents list shows `chunkCount`, the number of chunks stored for that file, on every profile.

To run the processes on the host, start only Postgres in Docker and load `.env` so `JWT_SECRET` is set:

```bash
docker compose up postgres
set -a && source .env && set +a
cd backend && ./mvnw spring-boot:run
cd frontend && npm install && npm run dev
```

## Switch to Bedrock

1. Set `SPRING_PROFILES_ACTIVE=bedrock`. Do not also enable `local-fake`. The API refuses to start if both are active.
2. Leave credentials on the default AWS chain. Set `AWS_REGION`. Set `BEDROCK_CHAT_MODEL` if you do not want the default inference profile in `application-bedrock.yml`.
3. Delete documents that were uploaded under `local-fake` and upload them again. Fake vectors and Titan vectors are not comparable.
4. Complete the Bedrock model-access steps in [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) before the first call.

## Environment variables

| Name | Purpose |
|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT` | Local Postgres, including the pgvector image |
| `DATABASE_URL` | JDBC URL. Compose points it at the `postgres` service |
| `NEXT_PUBLIC_API_URL` | Origin the browser uses for the API. Baked in at frontend build time |
| `JWT_SECRET` | HS256 key for the access cookie. At least 32 bytes. The API refuses to start without it |
| `FRONTEND_ORIGIN` | Single browser origin allowed to call the API with credentials |
| `SPRING_PROFILES_ACTIVE` | `local-fake` by default. Set `bedrock` to call Bedrock |
| `AWS_REGION` | Region used only by the `bedrock` profile. Access keys are not read from this file |
| `BEDROCK_CHAT_MODEL` | Bedrock chat model or inference profile id. Used only by the `bedrock` profile |
| `CHUNK_SIZE_TOKENS`, `CHUNK_OVERLAP_TOKENS` | Chunk window and overlap, counted as whitespace-separated words |
| `RETRIEVAL_TOP_K` | How many chunks are retrieved. Default 5 |
| `RETRIEVAL_MIN_SIMILARITY` | Minimum cosine similarity. Default 0.06 on `local-fake` and 0 otherwise. Below this, the API refuses without calling the chat model |
| `COOKIE_SECURE` | `auto` (Secure except on localhost), `true`, or `false` |
| `LOGIN_PER_MINUTE`, `CHAT_PER_MINUTE` | Rate limits. Chat and the stream share the chat limit |
| `CHAT_STREAM_TIMEOUT_MS` | How long a stream may stay open. Default 60000 |
| `PORT` | API port. Compose sets 8080 |

## Tests

```bash
cd backend && ./mvnw verify
cd frontend && npm test -- --coverage && npm run lint && npm run build
```

`./mvnw verify` runs the tests and the JaCoCo check. The evaluation harness is tagged `eval` and is excluded. Run it with:

```bash
cd backend && ./mvnw -Dgroups=eval -Dsurefire.excludedGroups=none test
```

That command rewrites [docs/evaluation.md](docs/evaluation.md). GitHub Actions runs the backend verify job, the frontend lint, test, coverage, and build, and both Docker image builds.

## API

All of these except the public routes require the `documind_access` cookie. Another user's document or conversation is a 404.

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/auth/register` | Create an account and set the cookie. Public |
| POST | `/api/auth/login` | Set the cookie. Public. Rate limited |
| POST | `/api/auth/logout` | Clear the cookie. Public |
| GET | `/api/auth/me` | Current user |
| POST | `/api/documents` | Upload a file. Returns 202 while ingestion finishes |
| GET | `/api/documents` | List the current user's documents |
| GET | `/api/documents/{id}` | One document |
| DELETE | `/api/documents/{id}` | Delete a document and its chunks |
| POST | `/api/chat` | Ask a question. Body: `question`, optional `documentIds`, optional `conversationId` |
| POST | `/api/chat/stream` | Same body. `text/event-stream` with `token`, `citations`, `done`, and `error` |
| GET | `/api/conversations` | List conversations |
| GET | `/api/conversations/{id}` | Messages and citations |
| DELETE | `/api/conversations/{id}` | Delete a conversation |
| GET | `/api/health`, `/actuator/health` | Public health checks |

Errors are JSON: `status`, `error`, `message`, `timestamp`, `path`. Rate limits add `Retry-After`.

## Design decisions

- **pgvector, in the same Postgres.** Embeddings sit next to the rows they describe. One database, one backup, and a cosine index (`vector_cosine_ops`) for the search. A separate vector service would mean a second store to keep in sync with `user_id`.
- **Our own `chunks` table.** Spring AI's vector-store starter would own the schema and would not know about `user_id` or `ON DELETE CASCADE`. The API writes vectors with `JdbcTemplate`. Spring AI is only the embedding and chat models.
- **Chunk size 800 words, overlap 100.** A token here is a whitespace-separated word, which is a rough stand-in for the model tokenizer. Overlap keeps a sentence that falls on a boundary in two chunks so a question can still hit it. Both numbers are configuration.
- **Similarity threshold.** Cosine distance from pgvector is turned into similarity with `1 - distance`. If no chunk clears the threshold, the API returns "I couldn't find that in your documents" and does not call the chat model.
- **Cookie auth.** The JWT is an httpOnly, SameSite=Lax cookie. JavaScript cannot read it, so a script in a document cannot exfiltrate the token. `Secure` is configurable. The browser sends that cookie to the API only when the page and the API are the same site, which is why production should put both behind one domain or one reverse proxy.
- **SSE over fetch.** `EventSource` cannot POST a JSON question. The chat page uses `fetch` with `credentials: "include"` and reads the stream. Stop aborts the request, and the server drops the model subscription.

More of the reasoning is in [docs/WALKTHROUGH.md](docs/WALKTHROUGH.md).

## Known limitations

- Scanned PDFs have no extractable text. They are marked failed. There is no OCR.
- Retrieval uses only the current question. The last three turns are sent to the chat model, but they are not part of the vector search.
- The original file is not stored. Only extracted chunks and embeddings are kept.
- A stopped stream leaves the partial text on screen and does not save it.

## Evaluation

[docs/evaluation.md](docs/evaluation.md) is the latest harness output. A `local-fake` run is labeled **NOT VALID** and is only a plumbing check. Quote retrieval numbers only from a `bedrock` run of that file. The questions and source documents are in [docs/eval](docs/eval).
