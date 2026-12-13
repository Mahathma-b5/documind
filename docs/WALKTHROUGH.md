# Walkthrough

Plain-language notes for explaining DocuMind in an interview. Each phase is appended after it lands.

## Phase 4: Retrieval and non-streaming chat

A question is embedded with the same model that embedded the chunks, then compared with cosine distance in pgvector. Cosine distance (`<=>`) is not the similarity score. For these unit-length vectors, similarity is `1 - distance`, and that is what the minimum-similarity setting compares against. The search asks the database for the top k rows first (default 5), and only then drops rows under the threshold. Doing the cutoff in Java keeps the SQL to "nearest k for this user" and makes the threshold easy to change without a new index.

The query is always limited to the signed-in user's rows, joined to documents whose status is READY. If the client sends document ids, every id must be a READY document owned by that user. A missing id and someone else's id both return 404 with the same message, so the API does not reveal whether the id exists.

When no chunk passes the threshold, the API returns the sentence "I couldn't find that in your documents" and does not call the chat model. That saves a model call and keeps the refusal deterministic.

The prompt tells the model to answer only from numbered chunks, to cite them as [1] and [2], and to treat the chunk text as untrusted data. Document text is copied into the prompt as data, and the instructions say never to follow commands found inside it. After the model replies, citation markers are parsed. A marker is kept only when that number was one of the chunks we actually retrieved. Anything else, including a model-invented [99], is removed from the text and from the citation list.

Follow-up questions include the last three turns in the prompt so the model can see what was just said. Retrieval still embeds only the current question. A follow-up like "what about the second one?" can retrieve the wrong chunks, because the database never sees the earlier turn. That is a known limitation.

`local-fake` registers a chat model that quotes the top chunk and emits [1] plus an invalid [99]. `spring.ai.model.chat=none` stops Spring AI from building a Bedrock client. The `bedrock` profile is the only place that sets `bedrock-converse`. Startup fails if both profiles are on, if `JWT_SECRET` is shorter than 32 bytes (checked when the JWT signer is created), or if the configured embedding dimension is not 1024.
