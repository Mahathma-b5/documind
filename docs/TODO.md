# TODO

- Streaming answers are not implemented yet.
- There is no evaluation set or measured retrieval quality. Any similarity number from `local-fake` is not a quality result, because those vectors are hashes, not Titan embeddings.
- Scanned PDFs have no extractable text and are marked failed. OCR is not planned.
- Original files are not stored. Only extracted chunks and embeddings are kept.
- Retrieval uses the current question only. Conversation history is sent to the chat model but is not part of the vector search.
- Bedrock chat and embeddings have not been executed. There is no AWS account on this machine.
- Rate limiting, request-id logging, security headers, and coverage gates are not in place yet.
- Stopping a stream keeps the partial text on screen, but that partial answer is not saved.
- Retrieval quality has not been measured. `local-fake` vectors are not Titan vectors.
