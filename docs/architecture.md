# Architecture

This scaffold runs three local processes. Document upload, embeddings, and cited answers are not implemented yet.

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

The browser talks to the API at `NEXT_PUBLIC_API_URL` (default `http://localhost:8080`). Postgres is on the Compose network for later Flyway migrations and vector search. The API does not open a database connection in this phase, so it can boot before any schema exists.
