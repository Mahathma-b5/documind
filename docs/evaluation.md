# Evaluation

**NOT VALID: fake embeddings, plumbing check only**

The numbers below are not retrieval quality. This run used the `local-fake` profile, which hashes text into vectors. Those vectors are not Titan embeddings and must not be quoted as results.

| Field | Value |
| --- | --- |
| Date | 2026-12-13 |
| Active profiles | local-fake, test |
| Embedding model | local-fake (not a Bedrock model) |
| Chat model | local-fake (not a Bedrock model) |
| Chunk overlap | 100 words |
| Timed retrieval k | 5 |
| Questions | 30 |
| Minimum similarity during this run | -1.0 |

## Plumbing output (not results)

### Chunk size 400 words

| Metric | Value |
| --- | --- |
| Chunks stored | 36 |
| Hit rate at k=1 | 3/25 |
| Hit rate at k=3 | 8/25 |
| Hit rate at k=5 | 12/25 |
| Retrieval latency p50 | 4 ms |
| Retrieval latency p95 | 6 ms |
| End-to-end latency p50 | 8 ms |
| End-to-end latency p95 | 14 ms |
| Citation accuracy | 3/25 |
| Refusal rate on unanswerable questions | 0/5 |

### Chunk size 800 words

| Metric | Value |
| --- | --- |
| Chunks stored | 24 |
| Hit rate at k=1 | 1/25 |
| Hit rate at k=3 | 2/25 |
| Hit rate at k=5 | 10/25 |
| Retrieval latency p50 | 3 ms |
| Retrieval latency p95 | 4 ms |
| End-to-end latency p50 | 6 ms |
| End-to-end latency p95 | 8 ms |
| Citation accuracy | 1/25 |
| Refusal rate on unanswerable questions | 0/5 |

### Chunk size 1200 words

| Metric | Value |
| --- | --- |
| Chunks stored | 12 |
| Hit rate at k=1 | 1/25 |
| Hit rate at k=3 | 4/25 |
| Hit rate at k=5 | 9/25 |
| Retrieval latency p50 | 1 ms |
| Retrieval latency p95 | 3 ms |
| End-to-end latency p50 | 4 ms |
| End-to-end latency p95 | 6 ms |
| Citation accuracy | 1/25 |
| Refusal rate on unanswerable questions | 0/5 |

## Re-run with Bedrock

1. Set `SPRING_PROFILES_ACTIVE=bedrock`. Do not also enable `local-fake`.
2. Leave credentials on the default AWS chain. Set `AWS_REGION` and, if needed, `BEDROCK_CHAT_MODEL`.
3. Delete any documents previously uploaded under `local-fake` and upload them again. Fake vectors and Titan vectors are not comparable, so mixed rows make search meaningless.
4. From `backend`, run `./mvnw -Dgroups=eval -Dsurefire.excludedGroups=none test`.
5. This test rewrites `docs/evaluation.md`. A Bedrock run is the only run that may be described as a result.
