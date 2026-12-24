# Maintainer Guide: On-Device API Key Vault & `workspace-terminal` Built-in Skill

This document summarizes the reference implementation in [`Aj-Niplex/rikkahub`](https://github.com/Aj-Niplex/rikkahub) for upstream issue [`rikkahub/rikkahub#2488`](https://github.com/rikkahub/rikkahub/issues/2488).

Both features are self-contained, leave MCP untouched (RikkaHub already has MCP OAuth), and keep `applicationId` and upstream Gradle configuration completely unchanged.

---

## 1. Feature Overview

### A. On-Device API Key Vault (`SecretVault`)
- **Zero-knowledge for AI models:** API keys are encrypted on-device with Android Keystore (`AES/GCM/NoPadding`, 256-bit key) and stored privately at `context.filesDir/secret_vault/vault.json`. AI models only see key names, `$ALIAS` env var names, and `{{secret:ALIAS}}` placeholders via `list_secrets`—never raw values.
- **Private in-chat key input (`request_secret`):** Reuses RikkaHub's existing human-in-the-loop tool card pattern (`ChatMessageTools.kt` / `AskUserTool`). Users paste keys into a masked password field (`KeyboardType.Password`, `autoCorrectEnabled = false`) that saves directly to the Vault on `Dispatchers.IO` and returns only safe metadata to the model.
- **Scoped in-memory injection into `workspace_shell`:**
  - `SecretVault.prepareShellCommand()` exports **only** the Vault keys referenced by the command as in-memory shell env vars (`export ALIAS='...'`), writing nothing to disk.
  - Explicit `{{secret:ALIAS}}` placeholders are rewritten to `${ALIAS}` shell references rather than raw unescaped interpolation.
- **Blind auto-capture for newly generated keys:**
  - Foreground commands (`run_in_background: false`) can pass `save_secret_alias` + optional `save_secret_json_key` (supports dot-paths like `data.api_key`), or print `RIKKAHUB_SECRET_SET:ALIAS=VALUE` to stdout.
  - The app encrypts and saves the new key to the Vault, replaces only the secret value with `[SAVED_TO_VAULT:ALIAS]`, and **still returns the rest of the command output** to the AI.
  - `save_secret_alias` / `save_secret_json_key` are rejected when `run_in_background=true`.
- **Defense-in-depth redaction & backup safety:**
  - Global redaction in `ChatToolFactory.withSecretRedaction()` covers tool outputs **and** thrown tool exception messages.
  - `SecretVault.redactSecrets()` scrubs raw values plus Base64 (standard & URL-safe), URL-encoded (`+` and `%20`), JSON-escaped, and Hex forms.
  - Read-only `scrubSecretSetLinesAndRedact()` protects `stderr`, `workspace_shell_output`, and `BackgroundShellManager` tails/notices without mutating the Vault; running background reads align to newline boundaries so secret markers aren't split across chunks.
  - Atomic temp-file rename with in-memory rollback on disk errors, `.corrupt` backup on malformed `vault.json`, and `secret_vault/` + `tool_outputs/` excluded in `data_extraction_rules.xml`.
  - `RequestLoggingInterceptor` redacts sensitive query parameters (`?key=`, `?token=`, etc.), expands sensitive header filtering (`x-goog-api-key`, `anthropic-api-key`, etc.), and skips buffering `isOneShot()` request bodies.
- **Settings UI (`SettingSecretsPage`):** Material 3 Expressive screen under Settings to add, rotate/update, copy `$ALIAS`/`{{secret:ALIAS}}`, or delete saved keys off the main thread.

### B. Built-in `workspace-terminal` Skill
- Bundled at `app/src/main/assets/builtin_skills/workspace-terminal/SKILL.md` and enabled by default in `Assistant.kt`.
- Gives models immediate awareness of PRoot/SSH environment limits, mount paths (`/workspace`, `/tool_outputs`), a one-shot toolchain check, and Vault usage—eliminating multi-minute environment probing loops.

---

## 2. File Map (19 Files Total)

### New Files (4)
| File | Purpose |
|---|---|
| `app/src/main/java/me/rerere/rikkahub/data/secret/SecretVault.kt` | Keystore AES-GCM vault, scoped shell injection, blind capture, encoded redaction, atomic disk persistence |
| `app/src/main/java/me/rerere/rikkahub/data/ai/tools/local/SecretVaultTool.kt` | `list_secrets` (metadata-only) and `request_secret` (HITL masked input) tools |
| `app/src/main/java/me/rerere/rikkahub/ui/pages/setting/SettingSecretsPage.kt` | Material 3 Expressive "API Key Vault" settings screen & add/update/delete dialogs |
| `app/src/main/assets/builtin_skills/workspace-terminal/SKILL.md` | Built-in skill documenting workspace terminal capabilities, limits, and Vault workflow |

### Modified Existing Files (15)
| Area | Files |
|---|---|
| **DI & Navigation** | `di/DataSourceModule.kt`, `di/AppModule.kt`, `RouteActivity.kt`, `ui/pages/setting/SettingPage.kt` |
| **Assistant & Local Tools** | `data/model/Assistant.kt`, `data/ai/tools/local/LocalToolOption.kt`, `data/ai/tools/local/LocalTools.kt`, `ui/pages/assistant/detail/AssistantLocalToolPage.kt` |
| **Terminal & Redaction** | `data/ai/tools/WorkspaceTools.kt`, `data/ai/tools/ChatToolFactory.kt`, `service/BackgroundShellManager.kt`, `data/ai/RequestLoggingInterceptor.kt` |
| **Chat HITL Card** | `ui/components/message/ChatMessageTools.kt`, `ui/floating/ChatFloatingContent.kt` |
| **Backup Exclusion** | `app/src/main/res/xml/data_extraction_rules.xml` |

---

## 3. Cherry-Picking / Adoption Notes

- **Want only the `workspace-terminal` skill?** You only need `app/src/main/assets/builtin_skills/workspace-terminal/SKILL.md` (optionally trimming Section 4 if not adopting the Vault) and adding `"workspace-terminal"` to `enabledSkills` in `Assistant.kt`.
- **Want the full implementation?** Review the two clean squash-merged PRs on this fork:
  - Core implementation: [`Aj-Niplex/rikkahub#1`](https://github.com/Aj-Niplex/rikkahub/pull/1)
  - Hardening & review fixes: [`Aj-Niplex/rikkahub#2`](https://github.com/Aj-Niplex/rikkahub/pull/2)
- **Localization note:** New UI labels in `SettingSecretsPage.kt`, `SettingPage.kt`, and `ChatMessageTools.kt` currently use English string literals (per `AGENTS.md`) and can be extracted into `res/values/strings.xml` if adopted upstream.

---

## 4. Verification

- Compiled cleanly against Android SDK 37.2 + JDK 21:
  ```bash
  ./gradlew :app:compileGithubDebugKotlin -x :web:buildWebUi --no-daemon
  # BUILD SUCCESSFUL
  ```
- Audited across multiple automated code-review (Codex) and security/UI review passes covering Keystore persistence, rollback, shell quoting, background output chunking, exception redaction, and Compose main-thread safety.
