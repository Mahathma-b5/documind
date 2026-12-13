# Architecture

The app runs three local processes. Sign-in stores accounts in Postgres and keeps the JWT in an httpOnly cookie. Upload extracts text, chunks it, and stores embeddings in `chunks`. Cited answers are not implemented yet.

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

The browser talks to the API at `NEXT_PUBLIC_API_URL` (default `http://localhost:8080`) and sends the auth cookie with `credentials: "include"`. CORS allows that only from `FRONTEND_ORIGIN`. Flyway creates `users`, enables pgvector, and creates `documents` and `chunks`. Embeddings come from the `local-fake` profile unless the process is started with the `bedrock` profile. `/api/auth/register`, `/api/auth/login`, `/api/auth/logout`, `/api/health`, and `/actuator/health` are public. `GET /api/auth/me` and every document route require a valid JWT, and document queries also filter on that user's id.
