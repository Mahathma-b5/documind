# DocuMind

A document question-and-answer app. This repository contains a Next.js UI, a Spring Boot API, and PostgreSQL with pgvector. Sign-in and document upload are in place. Retrieval and cited answers come in later phases.

## Local layout

```mermaid
flowchart LR
  browser[Browser]
  web[Next.js frontend]
  api[Spring Boot API]
  db[(Postgres with pgvector)]

  browser --> web
  browser --> api
  api --> db
```

The API connects to Postgres. Flyway creates `users`, enables pgvector, and creates `documents` and `chunks`. `GET /api/health` returns `{"status":"ok"}`. Actuator exposes `GET /actuator/health`. Both stay public. Every other route requires the `documind_access` cookie.

Upload accepts a PDF, text, or Markdown file up to 20 MB. The API does not keep the original file. It extracts text, splits it into overlapping chunks, embeds those chunks, and stores only the chunks. The default Spring profile is `local-fake`: embeddings are computed in-process and AWS is not called. `SPRING_PROFILES_ACTIVE=bedrock` is the opt-in that calls Amazon Titan Text Embeddings V2 through the default AWS credential chain.

## Setup

Java 21 (a newer JDK that can compile `--release 21` also works), Node.js 22, and Docker.

```bash
cp .env.example .env
docker compose up --build
```

The UI is at http://localhost:3000 and the API is at http://localhost:8080.

To run the processes on the host instead of in containers, load `.env` first so `JWT_SECRET` is set:

```bash
docker compose up postgres
set -a && source .env && set +a
cd backend && ./mvnw spring-boot:run
cd frontend && npm install && npm run dev
```

## Environment variables

| Name | Purpose |
|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT` | Local Postgres, including the pgvector image |
| `DATABASE_URL` | JDBC URL. Compose points it at the `postgres` service |
| `NEXT_PUBLIC_API_URL` | Origin the browser uses for the API. Baked in at frontend build time |
| `JWT_SECRET` | HS256 key for the access cookie. At least 32 bytes. The API refuses to start without it |
| `FRONTEND_ORIGIN` | Single browser origin allowed to call the API with credentials |
| `SPRING_PROFILES_ACTIVE` | `local-fake` by default. Set `bedrock` to call Titan. Tests also activate `test` so ingestion runs on the calling thread |
| `AWS_REGION` | Region read by the `bedrock` profile. The API does not read access keys from the environment |
| `CHUNK_SIZE_TOKENS`, `CHUNK_OVERLAP_TOKENS` | Chunk window and overlap, counted as whitespace-separated words |
| `PORT` | API port. Compose sets `8080` |

The `bedrock` profile uses the default AWS credential chain (environment, profile, or role). Do not commit access keys. The IAM action for embeddings is `bedrock:InvokeModel`. Compose, local runs, tests, and CI stay on `local-fake` until that profile is selected.

## Tests

```bash
cd backend && ./mvnw test
cd frontend && npm test && npm run lint && npm run build
```

GitHub Actions runs those checks on every pull request and push to `main`, and it builds both images.

## Design decisions

- **Spring Boot 3.5.16, not Boot 4.** The API stack is Boot 3.x. Spring Initializr no longer generates 3.x projects, so the parent version is set directly and the starters are the Boot 3 names (`spring-boot-starter-web`, not `starter-webmvc`).
- **Spring AI 1.1.8, not the 2.x line.** 1.1.x is the release line that supports Spring Boot 3.5. 2.x targets Boot 4. The BOM manages the Bedrock starter. Chat auto-config is turned off with `spring.ai.model.chat=none` until the chat phase.
- **Titan Text Embeddings V2 defaults to 1024 dimensions.** The model id is `amazon.titan-embed-text-v2:0`. Spring AI 1.1.8's Titan request type does not send a dimensions field, and AWS uses 1024 when that field is absent. `chunks.embedding` is `vector(1024)`.
- **Chunks live in our table.** Spring AI's vector-store starter would create its own schema and would not know about `user_id` or `ON DELETE CASCADE`. `JdbcTemplate` writes and searches `chunks`. Spring AI is used only as the `EmbeddingModel`.
- **The original file is not stored.** After text is extracted, the bytes exist only in the ingestion job's memory. A failed job rolls back any chunks from that attempt and marks the document `FAILED`.
- **One Postgres image, `pgvector/pgvector:pg16`.** `V2__enable_pgvector` creates the extension. Rows and embeddings share this database.
- **The access token is an httpOnly cookie.** `POST /api/auth/register` and `POST /api/auth/login` set `documind_access`. JavaScript cannot read it. `GET /api/auth/me` is the authenticated check. `POST /api/auth/logout` clears the cookie. Register, login, and logout stay public so an expired cookie can still be cleared.
- **Next.js 16 calls the route gate `src/proxy.ts`.** It is the old middleware file. It only checks that the cookie is present. `GET /api/auth/me` is what checks the signature.
- **`NEXT_PUBLIC_API_URL` points at localhost.** The page runs in the browser, so the API host is the machine's published port, not the Compose service name `backend`.
- **Java bytecode target is 21.** CI uses Temurin 21. Local JDKs newer than 21 can compile that target.

## Not built yet

Retrieval, citations, streaming chat, and the evaluation harness.
