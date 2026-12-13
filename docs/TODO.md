# TODO

- A stopped stream keeps partial text on screen, but that partial answer is not saved.
- Scanned PDFs have no extractable text and are marked failed. OCR is not planned.
- Original files are not stored. Only extracted chunks and embeddings are kept.
- Retrieval uses the current question only. Conversation history is sent to the chat model but is not part of the vector search.
- Bedrock chat and embeddings have not been executed. There is no AWS account on this machine.
- `npm audit` on 2026-12-13 reported 0 vulnerabilities. OWASP dependency-check was not run: the NVD feed is large and expects an API key.
- The frontend Content-Security-Policy allows inline scripts because the theme snippet is inline.
- Rate limiting uses the socket address, not a forwarded header. A reverse proxy must sit in front before that address means the real client.
- Retrieval quality has not been measured on Bedrock. `docs/evaluation.md` is a local-fake plumbing check and is marked NOT VALID.
- There is no Terraform stack. `docs/DEPLOYMENT.md` describes the AWS layout and is not applied.
- A demo GIF and a live URL are not recorded yet. The README marks both as placeholders.
