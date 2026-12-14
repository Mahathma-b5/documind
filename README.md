# DocuMind

DocuMind answers questions about documents you upload, and each citation points at a file and a page.

[![CI](https://github.com/Mahathma-b5/documind/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Mahathma-b5/documind/actions/workflows/ci.yml)
[![Java](https://img.shields.io/badge/Java-21-007396)](backend/pom.xml)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.16-6DB33F)](backend/pom.xml)
[![Next.js](https://img.shields.io/badge/Next.js-16.5.1-black)](frontend/package-lock.json)
[![PostgreSQL + pgvector](https://img.shields.io/badge/PostgreSQL%20%2B%20pgvector-16-336791)](docker-compose.yml)

<!--
Screenshots are not in the repo yet. Capture notes: docs/images/README.md
When docs/images/chat.png, docs/images/documents.png, and docs/images/demo.gif exist, replace this comment with:

![Chat](docs/images/chat.png)
![Documents](docs/images/documents.png)
![Demo](docs/images/demo.gif)
-->

## What it does

- Upload a PDF, text, or Markdown file. The API returns 202 and ingests it in the background.
- Each stored chunk keeps its page, and a citation names that file and page.
- If no chunk meets the similarity threshold, the API answers "I couldn't find that in your documents" and does not call the chat model.
- `POST /api/chat/stream` streams the answer as server-sent events.
- Documents and conversations are limited to the signed-in user. Another user's id is a 404.
- Conversations are saved. A follow-up puts the last three turns into the prompt.

## How it works

Ingestion:

```mermaid
flowchart TD
  upload[Upload a file]
  extract[Extract text by page]
  chunk[Split into word windows]
  embed[Embed each chunk]
  store[(pgvector)]
  upload --> extract --> chunk --> embed --> store
```

A question:

```mermaid
flowchart TD
  embedQ[Embed the question]
  search[Top-k cosine search limited to this user]
  gate{Similarity at least the threshold}
  refuse[Return the refusal sentence]
  prompt[Build the prompt from those chunks]
  model[Call the chat model]
  cite[Drop citation markers that were not retrieved]
  stream[Stream the answer]
  embedQ --> search --> gate
  gate -->|no| refuse
  gate -->|yes| prompt --> model --> cite --> stream
```

Locally there is no load balancer. The browser uses Next.js on port 3000 and the API on port 8080. The production shape is in [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).

## Tech stack

| Layer | What this repo uses |
| --- | --- |
| UI | Next.js 16.5.1, React 19.3.1, TypeScript 5.9.3 |
| API | Java 21, Spring Boot 3.5.16, Spring AI 1.1.8 |
| Data | PostgreSQL 16 with pgvector, image `pgvector/pgvector:pg16` |
| Auth | httpOnly JWT cookie, HS256 |
| Run | Docker Compose by default. CI is [`.github/workflows/ci.yml`](.github/workflows/ci.yml) |

Versions are the compile target, the lockfile, and the Compose image tag. Measured runtime details are in [docs/PROJECT_FACTS.md](docs/PROJECT_FACTS.md).

## Run it in 2 minutes

Docker is enough. Nothing calls AWS.

```bash
git clone https://github.com/Mahathma-b5/documind.git
cd documind && cp .env.example .env
docker compose up --build
```

Open http://localhost:3000 and sign up. The API is at http://localhost:8080.

`local-fake` is the default. Its embedder hashes stemmed words. Its chat stand-in is not a language model: it quotes one or two matching passages from the retrieved chunks, and a short heading can include the next lines under it. Answer quality in this mode says nothing about real retrieval quality. A file uploaded under a different profile must be deleted and uploaded again, because the vectors are not comparable.

Upload [docs/sample/north-pier-workshop.md](docs/sample/north-pier-workshop.md), then try:

1. Where is the North Pier Workshop?
2. What are the Tuesday hours?
3. What tools are in the tool crib?
4. What does the fire bell mean?
5. What soup is served at the cafe?

The handbook does not mention a cafe or soup, so the fifth question should be refused. Under `local-fake`, a question is answered only when stemmed words in the question and a chunk are similar enough to clear the threshold. Sharing a word does not guarantee a hit.

## Modes

| Profile | Embeddings | Chat | AWS | Use it when |
| --- | --- | --- | --- | --- |
| `local-fake` | In-process hash of stemmed words. Default similarity 0.06 | Quotes overlapping sentences. Not a language model | No | Default for a local run and for CI |
| `bedrock` | Titan Text Embeddings V2, `amazon.titan-embed-text-v2:0`. Default similarity 0.0 | Bedrock Converse. Default model `us.amazon.nova-lite-v1:0` | Yes | You want a real model and you have completed model access |

There is no `local-embed` profile. The API refuses to start if `local-fake` and `bedrock` are both active. Steps for Bedrock are in the section at the bottom.

## Quality

Recorded in [docs/PROJECT_FACTS.md](docs/PROJECT_FACTS.md) for commit `445ce5f`. No test code has changed since that measurement.

`cd backend && ./mvnw -B verify` reported 56 tests, 0 failures, 0 errors, and 0 skipped. JaCoCo on the six service classes was 276 lines covered and 54 missed, out of 330. The pom requires a line ratio of at least 0.80 for that bundle, and the check passed. The `eval` group is excluded from that command.

`cd frontend && npm test -- --coverage` reported 11 tests in 5 files. Vitest printed line coverage as `26.7% ( 106/397 )`.

[docs/evaluation.md](docs/evaluation.md) is a `local-fake` plumbing run. The file labels itself **NOT VALID**. It is not a measure of retrieval quality, and Bedrock has not been measured. Do not quote hit rates from it. Re-running the harness rewrites that file:

```bash
cd backend && ./mvnw -Dgroups=eval -Dsurefire.excludedGroups=none test
```

Questions and source text are in [docs/eval](docs/eval).

## Design decisions

- **pgvector in this Postgres.** Chunks and vectors share one database. Search uses an HNSW index with `vector_cosine_ops`.
- **Our own `chunks` table.** Rows carry `user_id` and are removed with the document. Spring AI supplies the embedding and chat models, not the table.
- **800 words, overlap 100.** Both counts are whitespace-separated words, not model tokens. They are configuration.
- **Threshold before the model.** Similarity is `1 - cosine distance`. Below the cutoff the API returns the refusal sentence and skips the chat call. `local-fake` defaults that cutoff to 0.06. Any other profile defaults it to 0.0 unless `RETRIEVAL_MIN_SIMILARITY` is set.
- **Cookie, not a header the page can read.** The JWT is httpOnly and SameSite=Lax. Production should put the UI and the API on one origin. See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).
- **Streaming with fetch.** `EventSource` cannot POST the question. Stop aborts the request. A stopped stream is not saved.

More of the reasoning is in [docs/WALKTHROUGH.md](docs/WALKTHROUGH.md).

## Known limitations

- A scanned PDF has no extractable text and is marked failed. There is no OCR.
- Search uses only the current question. Older turns go to the chat model, not to the vector query.
- The original file is not stored. Only chunks and embeddings are kept.
- Stopping a stream leaves the partial text on screen and does not save it.

## Roadmap

- Capture the chat screenshot, the documents screenshot, and the demo GIF described in [docs/images/README.md](docs/images/README.md).
- Deploy. [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) is the plan. It has not been applied, and there is no Terraform stack.
- Run the evaluation harness on Bedrock and replace the plumbing note in [docs/evaluation.md](docs/evaluation.md).

<details>
<summary>Environment variables</summary>

Copy [.env.example](.env.example) to `.env`. Do not put AWS access keys in it.

| Name | Purpose |
| --- | --- |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT` | Local Postgres, including the pgvector image |
| `DATABASE_URL` | JDBC URL. Compose points the API at the `postgres` service |
| `NEXT_PUBLIC_API_URL` | Origin the browser uses for the API. Baked in at frontend image build |
| `JWT_SECRET` | HS256 key for the access cookie. At least 32 bytes. The API refuses to start without it |
| `FRONTEND_ORIGIN` | Single browser origin allowed to call the API with credentials |
| `SPRING_PROFILES_ACTIVE` | `local-fake` by default. Set `bedrock` to call Bedrock |
| `AWS_REGION` | Used only by `bedrock`. Default in that profile file is `us-east-1` |
| `BEDROCK_CHAT_MODEL` | Chat model or inference profile id. Default `us.amazon.nova-lite-v1:0` |
| `CHUNK_SIZE_TOKENS`, `CHUNK_OVERLAP_TOKENS` | Window and overlap, counted as whitespace-separated words. Defaults 800 and 100 |
| `RETRIEVAL_TOP_K` | Chunks retrieved before the threshold. Default 5 |
| `RETRIEVAL_MIN_SIMILARITY` | Cosine cutoff. If unset, `local-fake` uses 0.06 ([application-local-fake.yml](backend/src/main/resources/application-local-fake.yml)) and `bedrock` uses 0.0 ([application.yml](backend/src/main/resources/application.yml)). The `test` profile, used only by tests, sets -1.0 |
| `COOKIE_SECURE` | `auto` (Secure except on localhost), `true`, or `false` |
| `LOGIN_PER_MINUTE`, `CHAT_PER_MINUTE` | Defaults 10 and 30. Login is counted by client address. Chat and `/api/chat/stream` share the chat limit, counted by user id |
| `CHAT_STREAM_TIMEOUT_MS` | How long a stream may stay open. Default 60000 |
| `PORT` | API port. Compose sets 8080 |

</details>

<details>
<summary>API reference</summary>

Public routes are register, login, logout, `/api/health`, and `/actuator/health`. Everything else needs the `documind_access` cookie.

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/api/auth/register` | Create an account and set the cookie |
| POST | `/api/auth/login` | Set the cookie. Rate limited |
| POST | `/api/auth/logout` | Clear the cookie |
| GET | `/api/auth/me` | Current user |
| POST | `/api/documents` | Upload. Returns 202 while ingestion finishes |
| GET | `/api/documents` | List the current user's documents |
| GET | `/api/documents/{id}` | One document, including page count and chunk count |
| DELETE | `/api/documents/{id}` | Delete a document and its chunks |
| POST | `/api/chat` | Body: `question`, optional `documentIds`, optional `conversationId` |
| POST | `/api/chat/stream` | Same body. Events: `token`, `citations`, `done`, `error` |
| GET | `/api/conversations` | List conversations |
| GET | `/api/conversations/{id}` | Messages and citations |
| DELETE | `/api/conversations/{id}` | Delete a conversation |
| GET | `/api/health`, `/actuator/health` | Health |

Errors are JSON: `status`, `error`, `message`, `timestamp`, `path`. A rate limit adds `Retry-After`.

</details>

<details>
<summary>Run on the host without Docker for the app</summary>

Postgres still runs in Docker. You need a JDK that can compile `--release 21` (CI uses Java 21) and Node.js 22.

```bash
cp .env.example .env
docker compose up postgres
set -a && source .env && set +a
cd backend && ./mvnw spring-boot:run
cd frontend && npm install && npm run dev
```

`./mvnw verify` also runs the JaCoCo check. Frontend CI is `npm test -- --coverage`, `npm run lint`, and `npm run build`.

</details>

<details>
<summary>Switch to Bedrock</summary>

1. Set `SPRING_PROFILES_ACTIVE=bedrock`. Do not also enable `local-fake`.
2. Leave credentials on the default AWS chain. Set `AWS_REGION` if you do not want `us-east-1`. Set `BEDROCK_CHAT_MODEL` to replace the default inference profile.
3. Delete documents uploaded under `local-fake` and upload them again. Hashed vectors and Titan vectors are not comparable.
4. Finish the model-access steps in [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) before the first call. That document is a plan, not a running stack.

The Bedrock profile does not set `RETRIEVAL_MIN_SIMILARITY`, so the cutoff stays at the `application.yml` default of 0.0 unless you set the variable.

</details>
