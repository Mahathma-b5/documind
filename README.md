# DocuMind

A document question-and-answer app. This repository currently contains the local scaffold: a Next.js UI, a Spring Boot API, and PostgreSQL with pgvector. Sign-in, upload, retrieval, and cited answers come in later phases.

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

Postgres is ready for later migrations. The API does not connect to it yet. `GET /api/health` returns `{"status":"ok"}`. Actuator exposes `GET /actuator/health`.

## Setup

Java 21 (a newer JDK that can compile `--release 21` also works), Node.js 22, and Docker.

```bash
cp .env.example .env
docker compose up --build
```

The UI is at http://localhost:3000 and the API is at http://localhost:8080.

To run the processes on the host instead of in containers:

```bash
docker compose up postgres
cd backend && ./mvnw spring-boot:run
cd frontend && npm install && npm run dev
```

## Environment variables

| Name | Purpose |
|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT` | Local Postgres, including the pgvector image |
| `NEXT_PUBLIC_API_URL` | Origin the browser uses for the API. Baked in at frontend build time |
| `AWS_REGION` | Region for Bedrock later. Unused by this scaffold |
| `PORT` | API port. Compose sets `8080` |

Bedrock will use the default AWS credential chain. Do not commit access keys. IAM permissions for `bedrock:InvokeModel` will be documented when chat and embeddings are added.

## Tests

```bash
cd backend && ./mvnw test
cd frontend && npm test && npm run lint && npm run build
```

GitHub Actions runs those checks on every pull request and push to `main`, and it builds both images.

## Design decisions

- **Spring Boot 3.5.16, not Boot 4.** The API stack is Boot 3.x. Spring Initializr no longer generates 3.x projects, so the parent version is set directly and the starters are the Boot 3 names (`spring-boot-starter-web`, not `starter-webmvc`).
- **One Postgres image, `pgvector/pgvector:pg16`.** Later phases store rows and embeddings in the same database. The vector extension is in the image. Creating the extension is a Flyway migration, which is not in this phase.
- **The API does not connect to Postgres yet.** A datasource with no schema would fail startup. Compose still starts Postgres and waits for it, so the database is there when migrations land.
- **`NEXT_PUBLIC_API_URL` points at localhost.** The page runs in the browser, so the API host is the machine's published port, not the Compose service name `backend`.
- **Java bytecode target is 21.** CI uses Temurin 21. Local JDKs newer than 21 can compile that target.

## Not built yet

Auth, document ingestion, retrieval, citations, streaming chat, and the evaluation harness.
