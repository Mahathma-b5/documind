# DocuMind

A document question-and-answer app. This repository contains a Next.js UI, a Spring Boot API, and PostgreSQL with pgvector. Sign-in is in place. Upload, retrieval, and cited answers come in later phases.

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

The API connects to Postgres and Flyway applies `V1__create_users`. `GET /api/health` returns `{"status":"ok"}`. Actuator exposes `GET /actuator/health`. Both stay public. Every other route requires the `documind_access` cookie.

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
| `AWS_REGION` | Region for Bedrock later. Unused by sign-in |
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
- **One Postgres image, `pgvector/pgvector:pg16`.** Later phases store rows and embeddings in the same database. The vector extension is in the image. This phase does not create the extension. `V1__create_users` only creates the account table.
- **The access token is an httpOnly cookie.** `POST /api/auth/register` and `POST /api/auth/login` set `documind_access`. JavaScript cannot read it. `GET /api/auth/me` is the authenticated check. `POST /api/auth/logout` clears the cookie. Register, login, and logout stay public so an expired cookie can still be cleared.
- **Next.js 16 calls the route gate `src/proxy.ts`.** It is the old middleware file. It only checks that the cookie is present. `GET /api/auth/me` is what checks the signature.
- **`NEXT_PUBLIC_API_URL` points at localhost.** The page runs in the browser, so the API host is the machine's published port, not the Compose service name `backend`.
- **Java bytecode target is 21.** CI uses Temurin 21. Local JDKs newer than 21 can compile that target.

## Not built yet

Document ingestion, retrieval, citations, streaming chat, and the evaluation harness.
