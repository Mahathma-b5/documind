# Project facts

Measured from commit `445ce5f4b5e8b5317627e4b3ae78f88f6c8cce5d` (`git -C /Users/mahathmareddy/Desktop/documind log -1 --format='%H %ci %s'` printed `445ce5f4b5e8b5317627e4b3ae78f88f6c8cce5d 2026-12-13 20:08:51 -0500 Stem local-fake tokens so a related question clears the similarity cutoff.`).

Every number below is from a command run against that tree or against the compose process that was already running. Ratios are the Python `repr` of `covered / (covered + missed)` on the integer counts from the report. They are not rounded.

## 1. Stack

| Piece | Value | Command |
| --- | --- | --- |
| Host JDK | `openjdk version "25.0.2" 2026-01-20`, Homebrew, build 25.0.2 | `java -version` |
| Host javac | `javac 25.0.2` | `javac -version` |
| JDK inside the running API container | `openjdk version "21.0.13.1" 2026-11-17 LTS`, Temurin-21.0.13.1+2 | `docker exec documind-backend-1 java -version` |
| Java release in the build | `21` (`<java.version>21</java.version>`) | `backend/pom.xml` |
| Jar build JDK spec | `Build-Jdk-Spec: 21` | `META-INF/MANIFEST.MF` inside the running `/app/app.jar` |
| Spring Boot | `3.5.16` parent in `backend/pom.xml`, and `Spring-Boot-Version: 3.5.16` in that same manifest | pom and manifest |
| Spring AI | `1.1.8` (`<spring-ai.version>1.1.8</spring-ai.version>`) | `backend/pom.xml` |
| Node | `v22.23.3` | `node -v` |
| npm | `10.9.9` | `npm -v` |
| Next.js | `16.5.1` | `frontend/package-lock.json` packages `node_modules/next` |
| React | `19.3.1` | lockfile `node_modules/react` |
| react-dom | `19.3.1` | lockfile `node_modules/react-dom` |
| TypeScript | `5.9.3` | lockfile `node_modules/typescript` (`package.json` declares `"typescript": "^5"`) |
| Postgres server | `PostgreSQL 16.16 (Debian 16.16-1.pgdg13+1) on aarch64-unknown-linux-gnu, compiled by gcc (Debian 14.2.0-19) 14.2.0, 64-bit` | `docker exec documind-postgres-1 psql -U documind -d documind -c "SELECT version();"` |
| pgvector extension | `vector` `1.0.0` | same `psql` session, `SELECT extname, extversion FROM pg_extension WHERE extname = 'vector';` |
| Postgres image | `pgvector/pgvector:pg16`, repo digest `sha256:e6d8e5e37ceb25639628e11ca011b90ff6f2b7beb9c2698b2575f3b0038a4c30`, created `2026-12-08T10:07:13.778788174Z` | `docker image inspect pgvector/pgvector:pg16 --format 'id={{.Id}} created={{.Created}} repo={{.RepoDigests}}'` |
| Docker server | `28.0.4` | `docker version --format '{{.Server.Version}}'` |

The timings in section 6 were served by container `documind-backend-1`, image id `sha256:9e158ba47dcd87460d4834b6b022dba1945e2926619367c1d3d230cb1a78b48b`, created `2026-12-14T01:10:59.005253507Z`. `python3` reading that jar with `zipfile` found `BOOT-INF/classes/com/documind/ingestion/TokenNormalizer.class`.

## 2. Backend `./mvnw -B verify`

Command, from `backend/`: `./mvnw -B verify`

Maven printed `Tests run: 56, Failures: 0, Errors: 0, Skipped: 0`, then `All coverage checks have been met.` and `BUILD SUCCESS`. `Total time:  18.147 s`. `Finished at: 2026-12-13T20:19:33-05:00`.

`backend/pom.xml` sets `<surefire.excludedGroups>eval</surefire.excludedGroups>`. This verify did not run the `eval` group. No retrieval hit rate was measured.

JaCoCo report written by that run: `backend/target/site/jacoco/jacoco.csv`, 6046 bytes, mtime `2026-12-13T20:19:33.376763`. The verify log said `Analyzed bundle 'documind' with 83 classes`. The CSV has 83 data rows. Plugin line in the log: `jacoco:0.8.12`.

Overall, summed from every CSV row:

| Counter | Covered | Missed | Total | `covered / total` |
| --- | --- | --- | --- | --- |
| LINE | 1056 | 139 | 1195 | `0.8836820083682009` |
| BRANCH | 384 | 157 | 541 | `0.7097966728280961` |

Service classes are the CSV rows whose `PACKAGE + "." + CLASS` is exactly the class name. Inner-class rows are not included in these six lines. They are listed after the table and are part of the overall 83-row totals.

| Class | LINE covered | LINE missed | LINE total | BRANCH covered | BRANCH missed | BRANCH total |
| --- | --- | --- | --- | --- | --- | --- |
| `com.documind.auth.AuthService` | 24 | 3 | 27 | 8 | 0 | 8 |
| `com.documind.chat.ChatService` | 140 | 32 | 172 | 34 | 14 | 48 |
| `com.documind.chat.ConversationService` | 24 | 2 | 26 | 3 | 1 | 4 |
| `com.documind.chat.RetrievalService` | 15 | 0 | 15 | 8 | 0 | 8 |
| `com.documind.document.DocumentService` | 33 | 7 | 40 | 5 | 3 | 8 |
| `com.documind.ingestion.IngestionService` | 40 | 10 | 50 | 15 | 9 | 24 |

Sum of those six rows: LINE 276 covered, 54 missed, 330 total, ratio `0.8363636363636363`. BRANCH 73 covered, 27 missed, 100 total, ratio `0.73`.

The check in `backend/pom.xml` requires LINE `COVEREDRATIO` of at least `0.80` on the bundle of those six class names. The verify log said the check passed. The check goal did not print its own ratio. The ratios above are the CSV sums.

Other rows whose class name starts with one of those six, not included in the six-row sum: `AuthService.AuthResult` LINE 1/0, `ChatService.DonePayload` 1/0, `ChatService.Saved` 1/0, `ChatService.ErrorPayload` 1/0, `ChatService.TokenPayload` 1/0, `ConversationService.ConversationDetail` 3/0, `ConversationService.MessageView` 1/0, `ConversationService.ConversationSummary` 1/0, `ConversationService.new TypeReference() {...}` 1/0. Each of those rows had BRANCH covered 0 and missed 0.

## 3. Frontend `npm test -- --coverage`

Command, from `frontend/`: `npm test -- --coverage`

The script is `vitest run`. Vitest printed `RUN v5.1.2` and:

```
Test Files  5 passed (5)
     Tests  11 passed (11)
  Duration  2.14s
```

Coverage summary printed by that command:

```
Statements   : 26.55% ( 107/403 )
Branches     : 37.5% ( 90/240 )
Functions    : 24.17% ( 22/91 )
Lines        : 26.7% ( 106/397 )
```

The `All files` row of the same table was `26.55` statements, `37.5` branches, `24.17` functions, `26.7` lines. Those percentages are the text Vitest printed.

## 4. Size

Line counts are newline counts (`data.count(b"\n")`), the same rule as `wc -l`. They include blank lines and comments. Spot check: `wc -l backend/src/main/java/com/documind/chat/LocalFakeChatModel.java` printed `324`, and the script counted 324 for that file.

| Set | Files | Lines | What was counted |
| --- | --- | --- | --- |
| Backend main | 68 | 3242 | `backend/src/main/java/**/*.java` |
| Backend test | 23 | 1906 | `backend/src/test/java/**/*.java`, including `RetrievalEvalTest.java` |
| Frontend code | 25 | 1395 | `frontend/src/**/*.ts` and `*.tsx`, excluding `*.test.ts` and `*.test.tsx` |
| Frontend test | 5 | 308 | `frontend/src/**/*.test.ts` and `*.test.tsx` |
| Pages | 5 | 519 | `frontend/src/app/**/page.tsx` |
| Components | 9 | 569 | `frontend/src/components/**/*.tsx` excluding `*.test.tsx` |

Pages: `src/app/page.tsx`, `src/app/login/page.tsx`, `src/app/register/page.tsx`, `src/app/documents/page.tsx`, `src/app/chat/page.tsx`.

Components: `app-heading.tsx`, `chat-workspace.tsx`, `document-list.tsx`, `login-form.tsx`, `message-body.tsx`, `register-form.tsx`, `ui/button.tsx`, `ui/input.tsx`, `ui/label.tsx`.

REST mappings from `rg '@(Get|Post|Put|Patch|Delete|Request)Mapping' backend/src/main/java`. Two of those lines are class-level prefixes (`@RequestMapping("/api/auth")` and `@RequestMapping("/api/documents")`), not separate routes. The 14 method routes are:

- `POST /api/auth/register`
- `POST /api/auth/login`
- `POST /api/auth/logout`
- `GET /api/auth/me`
- `POST /api/documents`
- `GET /api/documents`
- `GET /api/documents/{id}`
- `DELETE /api/documents/{id}`
- `GET /api/conversations`
- `GET /api/conversations/{id}`
- `DELETE /api/conversations/{id}`
- `POST /api/chat`
- `POST /api/chat/stream`
- `GET /api/health`

Curled on the running API, separate from those 14: `GET /api/health` returned `{"status":"ok"}` with HTTP 200. `GET /actuator/health` returned `{"status":"UP","groups":["liveness","readiness"]}`. `GET /actuator/health/liveness` and `GET /actuator/health/readiness` each returned `{"status":"UP"}`.

Flyway files: 4 (`V1__create_users.sql` 8 lines, `V2__enable_pgvector.sql` 1 line, `V3__create_documents_and_chunks.sql` 28 lines, `V4__create_conversations.sql` 20 lines). V2 is `CREATE EXTENSION IF NOT EXISTS vector;`.

`CREATE TABLE` in those files: `users`, `documents`, `chunks`, `conversations`, `messages` (5). Live `pg_tables` for schema `public`: those five plus `flyway_schema_history` (6).

## 5. Settings

Read from `BOOT-INF/classes/application.yml` and `application-local-fake.yml` inside the running `/app/app.jar`, and from `docker exec documind-backend-1 printenv` for each name.

| Setting | Value on the process that served section 6 | Evidence |
| --- | --- | --- |
| Chunk size | 800 | container env `CHUNK_SIZE_TOKENS=800`. Jar default is also `800`. |
| Chunk overlap | 100 | container env `CHUNK_OVERLAP_TOKENS=100`. Jar default is also `100`. |
| Top-k | 5 | `RETRIEVAL_TOP_K` unset in the container. Jar: `top-k: ${RETRIEVAL_TOP_K:5}`. |
| Similarity threshold | 0.06 on this process | `SPRING_PROFILES_ACTIVE=local-fake` and `RETRIEVAL_MIN_SIMILARITY` unset. Jar `application-local-fake.yml`: `min-similarity: ${RETRIEVAL_MIN_SIMILARITY:0.06}`. The same jar's `application.yml` default, used when that profile file is not active, is `0.0`. The live JVM property was not read back from the process. |
| Embedding dimensions | 1024 | Jar `app.embedding.dimensions: 1024`. Live column: `embedding vector(1024)` from `pg_attribute`. |
| Index | `chunks_embedding_hnsw`, `USING hnsw (embedding vector_cosine_ops)` | `SELECT indexname, indexdef FROM pg_indexes WHERE tablename = 'chunks';` |
| Max upload | servlet `20MB` and `app.ingestion.max-bytes: 20971520` | both literals in the jar `application.yml`. `python3` printed `20 * 1024 * 1024` = `20971520`. |
| Login rate limit | 10 per minute | `LOGIN_PER_MINUTE` unset in the container. Jar default `login-per-minute: ${LOGIN_PER_MINUTE:10}`. |
| Chat rate limit | 30 per minute | `CHAT_PER_MINUTE` unset in the container. Jar default `chat-per-minute: ${CHAT_PER_MINUTE:30}`. |

`docker-compose.yml` passes `CHUNK_SIZE_TOKENS` and `CHUNK_OVERLAP_TOKENS` into the backend. It does not pass `LOGIN_PER_MINUTE`, `CHAT_PER_MINUTE`, or `RETRIEVAL_MIN_SIMILARITY`. The host `.env` contains `LOGIN_PER_MINUTE=10` and `CHAT_PER_MINUTE=30` and does not contain `RETRIEVAL_MIN_SIMILARITY`. Those `.env` lines are not what the container process sees unless compose injects them. It does not, for those three names.

## 6. Local timings (local-fake, app overhead only)

Target: `http://127.0.0.1:8080` on `documind-backend-1`, profile `local-fake` from section 5. No Bedrock call was made. The script was `python3 /tmp/documind-facts-bench.py`. It registered a throwaway user, uploaded one PDF, then called `POST /api/chat` 50 times. The password was random and is not recorded. The script printed `email facts-4ad034cb8992@example.com`.

Sample PDF, written by that script with three page strings (`Page one sample token cedar-lantern.`, `Page two sample token birch-harbor.`, `Page three sample token maple-depot.`):

| Fact | Value |
| --- | --- |
| File size | 1190 bytes (`pdf_bytes` and the API `sizeBytes`) |
| Pages written | 3 |
| `/Type /Page ` count (trailing space) | 3 |
| `/Type /Pages` count | 1 |
| `/Type /Page` count with no trailing space | 4, because that substring also matches `/Type /Pages` |
| Upload HTTP | 202, body `status` `PROCESSING`, `pageCount` null, `chunkCount` 0 |
| Upload request time | `0.01670520799999997` seconds |
| Polls after upload | 1, each after `time.sleep(0.1)` |
| Wall clock until READY | `0.13023554200000004` seconds |

The wall clock starts before `POST /api/documents` and stops when `GET /api/documents/{id}` returns. It includes that one 0.1 second sleep. It is not a CPU profile.

Ready body: document `89bc0fd8-8160-4f07-b032-4727efd47df9`, `status` `READY`, `pageCount` 3, `chunkCount` 3, `sizeBytes` 1190.

Chat: 50 `POST /api/chat` calls, question `What is the sample token on page one?`, HTTP 200 on all 50 (`chat_status_counts {200: 50}`). `time.sleep(2.05)` ran between calls and is not inside the timer. One distinct answer, printed for every call:

`[1] Page one sample token cedar-lantern. [2] Page two sample token birch-harbor.`

Latency is `time.perf_counter` around each request, in seconds. Percentiles use nearest rank: `rank = ceil(p/100*n)` with `n = 50`, 1-based into the sorted list.

| Stat | Rank | Seconds |
| --- | --- | --- |
| min | 1 | `0.011448041000001297` |
| p50 | 25 | `0.03003095799999933` |
| p95 | 48 | `0.05319595800000343` |
| max | 50 | `0.08915400000000062` |

Sorted seconds, as printed:

```
0.011448041000001297
0.01634220800000108
0.01814349999999998
0.020413832999999215
0.024499500000001007
0.025211583000000815
0.02546616700000115
0.025527041999999334
0.025832416999989505
0.025854125000009276
0.0259410000000031
0.02614583299998685
0.026214250000009542
0.026446958999997605
0.026504750000000854
0.02656779200000159
0.02678291700000557
0.026963875000006965
0.027005250000000203
0.027687291999995978
0.028326166999999458
0.028446334000001627
0.029086875000004397
0.029977167000000193
0.03003095799999933
0.0309072499999985
0.03115449999999953
0.031201625000001343
0.03127095800000035
0.03135799999999733
0.031842709000002856
0.03189091599999472
0.03206487500000321
0.032347708000003195
0.0325389579999964
0.03334249999999983
0.033990416999998274
0.03472095800000119
0.035502375000000086
0.03968779199999517
0.04122570799999892
0.04213974999999692
0.04558424999999744
0.04626220800000169
0.04657679099999967
0.046786041000004275
0.0499072500000004
0.05319595800000343
0.08592570800000487
0.08915400000000062
```

## 7. Claims

### Safe to claim

- This commit's `./mvnw -B verify` ran 56 tests with 0 failures, 0 errors, and 0 skipped. The `eval` group was excluded by the pom.
- That same run's JaCoCo CSV sums to 1056 covered lines and 139 missed lines (1195), and 384 covered branches and 157 missed branches (541).
- The six service-class rows in that CSV sum to 276/330 lines (`0.8363636363636363`) and 73/100 branches (`0.73`). The verify log said the LINE coverage check was met. The configured minimum is 0.80.
- `npm test -- --coverage` passed 11 tests in 5 files. Vitest printed line coverage `26.7% ( 106/397 )`.
- The running local API answered `GET /api/health` with `{"status":"ok"}`, and the three actuator health URLs above with `UP`.
- The running database is PostgreSQL 16.16 with pgvector 1.0.0, column `chunks.embedding` of type `vector(1024)`, and HNSW index `chunks_embedding_hnsw` using `vector_cosine_ops`.
- On that local-fake process, one 1190-byte PDF with 3 pages reached `READY` with `pageCount` 3 and `chunkCount` 3. The wall clock in section 6 includes one 0.1 second poll sleep.
- Fifty `POST /api/chat` calls in that same run returned HTTP 200. The latency figures in section 6 are that run only.

### Not safe to claim yet

- A retrieval hit rate, recall, or accuracy number. The `eval` group was not run. `docs/evaluation.md` was not regenerated for this commit, and a local-fake eval is not a quality result.
- Anything about Amazon Bedrock, Titan embeddings, or the Nova chat model. This run did not call AWS. Cost, latency, and answer quality on Bedrock were not measured.
- That the timed answer was limited to the asked page. Every one of the 50 responses quoted page one and page two.
- That local-fake search is semantic, or that the 0.06 cutoff was measured against a corpus. 0.06 is the profile default in the jar. The vectors are hashed tokens.
- That the section 6 latencies apply in production, on another machine, for another file, or for another question. They are one local Docker process and one question.
- A live public URL, a deployment, or uptime. Not measured.
- Scanned-PDF behavior. This PDF had a text drawing operator. No scanned file was uploaded.
- Rate-limit behavior. The 50 chats were spaced by 2.05 seconds so they would stay under the 30-per-minute default. No 429 was observed, and no saturation test was run.
- That the UI is covered by tests. Vitest printed `26.7%` lines (`106/397`).
- A security audit, a BCrypt cost factor, or a dependency-vulnerability count. Not measured in this run.
- That the app runs on the host JDK 25. The container that served traffic printed Temurin `21.0.13.1`. The jar manifest says `Build-Jdk-Spec: 21`.
