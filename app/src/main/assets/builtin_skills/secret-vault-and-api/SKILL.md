---
name: secret-vault-and-api
description: >-
  Zero-leak API key management and authenticated HTTP requests using KaizenManas's encrypted
  Secret Vault (list_secrets, request_secret, save_secret, delete_secret, vault_http_request).
  Load before calling any authenticated external API or handling tokens/credentials.
---

# Secret Vault & Authenticated API Guide

KaizenManas keeps all API keys, tokens, and passwords in an encrypted on-device Vault. Models **never** see raw secret values—they are automatically redacted to `[REDACTED:ALIAS]`.

## 1. Always Check Saved Keys First
1. Call `list_secrets` to inspect available aliases (e.g., `GITHUB_TOKEN`, `OPENAI_API_KEY`, `YOUTUBE_API_KEY`).
2. If a required key is missing, **never** ask the user to paste a secret into chat. Call `request_secret(alias="KEY_NAME", reason="Explain why this key is needed")` to open the masked Vault input card.
3. `save_secret` and `delete_secret` require explicit user approval—only call them when the user asks to store or remove a key.

## 2. Prefer `vault_http_request` Over Shell `curl`
For REST or GraphQL API calls, use **`vault_http_request`** directly on the Android host—it is faster, does not require booting PRoot, and never exposes raw keys to shell arguments or process lists:
- Pass `method` (`GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `HEAD`), `url`, optional `headers`, optional `body`, and optional `content_type`.
- Inject credentials using `{{secret:ALIAS}}` placeholders in `url`, `headers`, or `body`:
  - Example header: `{"Authorization": "Bearer {{secret:GITHUB_TOKEN}}", "Accept": "application/vnd.github+json"}`
- All responses are automatically scrubbed before returning to you.

## 3. Using Vault Keys Inside `workspace_shell`
When a CLI tool (`gh`, `git`, Python SDK, Node script) needs a key inside PRoot:
- Every allowed Vault alias is **auto-injected in memory as `$ALIAS`** (`os.environ["ALIAS"]` in Python, `process.env.ALIAS` in Node, `$GITHUB_TOKEN` in bash). Nothing is written to disk.
- To capture a newly generated token from a **foreground** command (`run_in_background: false`) without seeing it:
  - Pass `save_secret_alias: "MY_TOKEN"` (with optional `save_secret_json_key: "access_token"` or `"data.token"`), **OR**
  - Print `RIKKAHUB_SECRET_SET:MY_TOKEN=<value>` on its own stdout line.
- Never attempt to `echo`, base64-encode, or exfiltrate Vault secrets. Respect per-agent secret policy restrictions and approval prompts.
