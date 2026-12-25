# KaizenManas Advanced — Antigravity / Helium Full Context Handoff

> **Last Updated**: 2026-12-25 (`v1.0.0-alpha18`, `versionCode = 18`)
> **Repository**: `https://github.com/Aj-Niplex/KaizenManas-Advanced` (**Public**, default branch `main`)
> **Companion Rootfs Repo**: `https://github.com/Aj-Niplex/kaizen-ubuntu-rootfs`
> **Package ID**: `com.niplex.kaizenmanas` (debug: `com.niplex.kaizenmanas.debug`)
> **Owner**: Adarsh Jaiswal (`Aj-Niplex`)

---

## 1. Project Identity & Design System
- **App**: **KaizenManas Advanced** — a native Android multi-agent AI OS built on Kotlin + Jetpack Compose + Material 3 + PRoot Ubuntu Linux workspaces + Encrypted API Key Vault + Dual Obsidian Vaults.
- **Visual Design Language (AMOLED Glass v2)**:
  - Pure AMOLED black canvas (`#000000`)
  - Elevated frosted dark glass cards (`#121216` / `#141416`) with `1.dp` white-alpha (`0.08–0.12f`) hairline borders, `22.dp` outer corners, `6.dp` inner corners
  - Squircle tinted icon badges (`RoundedCornerShape(13.dp)`) in `CardGroupIcon`
  - **Strict Clean Chat UI Rules**:
    - NO `▸ Expand` / `▾` message collapse buttons (removed in `alpha18` — messages always render in full)
    - NO `Cloud` / HiddenCloud pill in `ChatInput` (deferred for later; removed in `alpha18`)
    - Top bar outline icon (`☰`) opens **Conversation Map**; 3-dot `⋮` menu has **Clear screen**, **Export**, and **Delete** (no duplicate Conversation Map)
    - Zero legacy RikkaHub branding, zero QQ/Discord links, zero DeepSeek/SiliconFlow promos

---

## 2. Build & Packaging Commands
```bash
# Build arm64-v8a debug APK (skips web UI rebuild for speed)
./gradlew :app:assembleGithubDebug -x :web:buildWebUi --no-daemon

# Output APK:
# app/build/outputs/apk/github/debug/app-github-arm64-v8a-debug.apk
```
- **Versioning**: `app/build.gradle.kts` (`versionCode = 18`, `versionName = "1.0.0-alpha18"`).
- **Important**: Always bump `versionCode` & `versionName`, update `CHANGELOG.md` and `README.md`, and push to `main`. Never force-push.

---

## 3. Complete Feature Map (Where Everything Lives)

### A. 10+ Specialist Subagents & 3-Tier Hierarchy
- `app/src/main/java/me/rerere/rikkahub/data/datastore/DefaultSettings.kt`:
  - **11 built-in agents**: `@pa` (Kaizen PA — Tier 1 Executive) + **10 specialist subagents** (Tier 2 Swarm Leads): `@coder`, `@researcher`, `@designer`, `@debugger`, `@planner`, `@analyst`, `@writer`, `@devops`, `@github`, `@youtube`.
- `app/src/main/java/me/rerere/rikkahub/data/datastore/SettingsNormalization.kt`:
  - Auto-seeds missing built-in subagents on upgrade when a user has `<= 4` legacy agents.
- `app/src/main/java/me/rerere/rikkahub/data/ai/tools/KaizenHarnessTools.kt`:
  - Multi-agent harness tools (`list_agents_and_groups`, `create_agent`, `create_head_of_department`, `create_group`, `send_agent_dm`, `configure_agent_permissions`, `todo_manage`, `session_search`, `schedule_agent_task`, `log_department_update`, `get_department_logs`, `request_escalation_approval`, `resolve_escalation_approval`).
  - **PA Workspace & Vault Request Tool** (`request_workspace_or_vault`): Approval-gated (`needsApproval = { true }`, protected in `AUTO_MODE_PROTECTED_TOOLS` in `ChatToolFactory.kt`) so `@pa` can ask the user to create a new Linux Workspace or connect/initialize a User or Agent Obsidian Vault.

### B. Dual Obsidian Vaults (User + Agent)
- `Settings.kt`, `PreferencesStore.kt`, `SettingsFields.kt`: `userObsidianVaultPath`, `agentObsidianVaultPath`.
- `SettingPage.kt`: **"Obsidian Vaults & Updates"** `CardGroup` with SAF `OpenDocumentTree` folder pickers for **Connect User Obsidian Vault** and **Connect Agent Obsidian Vault** (plus Reset buttons).
- `KaizenHarnessTools.kt` (`resolveObsidianVaultDir`) & `RepositoryModule.kt`: Both the 9 Obsidian tools (`obsidian_*`) and PRoot bind-mounts (`/obsidian/user`, `/obsidian/agent`) dynamically use the user-connected folders when configured, falling back to `filesDir/obsidian_vaults/{user,agent}`.

### C. Shared Global Linux Rootfs & Background Download
- `workspace/src/main/java/me/rerere/workspace/WorkspaceManager.kt` & `RootfsInstaller.kt`:
  - All local workspaces share a single `_shared_linux` rootfs so packages/OS are downloaded once and reused across unlimited workspaces while keeping each workspace's `/workspace` isolated.
- `app/src/main/java/me/rerere/rikkahub/service/RootfsDownloadForegroundService.kt` & `RootfsDownloadManager.kt`:
  - Foreground Service with live notification progress bar so rootfs download & extraction continue when leaving the screen or minimizing the app.

### D. 9 Default Built-in System Skills
- `app/src/main/java/me/rerere/rikkahub/data/skills/BuiltinSkills.kt` & `Assistant.kt` (`DEFAULT_BUILTIN_SKILLS`):
  - `workspace-terminal`, `secret-vault-and-api`, `kaizen-org-hierarchy`, `obsidian-vault`, `web-research-and-memory`, `media-charts-and-device`, `youtube-and-github-workflows`, `skill-creator`, `browser-automation`.

### E. Auto Mode, Cute Animated Agents, Lemur Browser & Live Mouse Cursor
- `ChatInput.kt` & `ChatToolFactory.kt`:
  - 1-tap `Auto` pill (`settings.autoApproveTools`) skips routine tool confirmations while protecting `ask_user`, `request_secret`, `save_secret`, `delete_secret`, and `request_workspace_or_vault`.
- `app/src/main/java/me/rerere/rikkahub/ui/components/ui/CuteAgentAvatar.kt`:
  - Animated blinking/scanning eyes + glowing mini laptop & typing paws when working.
- `app/src/main/java/me/rerere/rikkahub/data/ai/tools/local/LemurBrowserTool.kt` & `AgentCursorOverlay.kt`:
  - `lemur_browser_control` targeting Lemur Browser (`com.lemurbrowser.exts` for Chrome extensions on Android) + live animated mouse cursor & click ripple overlay.

### F. Grok-Style Floating AMOLED TTS Pill
- `app/src/main/java/me/rerere/rikkahub/ui/components/ai/TTSController.kt`:
  - Floating `#161619` frosted dark glass pill above the input bar with Play/Pause, -15s/+15s seek, speed capsule (`0.75x`–`2x`), elapsed timer, close button, and bottom progress bar.

### G. Twice-Daily IST Auto-Update + Manual Trigger Update
- `app/src/main/java/me/rerere/rikkahub/service/KaizenUpdateWindowManager.kt` & `RouteActivity.kt`:
  - Checks GitHub Releases at 12:00 PM IST & 12:00 AM IST; shows maintenance popup during 11:55–12:05 AM/PM IST only if an update exists, notifies AI agents via `WorkspaceReminderTransformer.kt` to checkpoint and stop cleanly, and triggers APK install.
- `SettingPage.kt` & `SettingAboutPage.kt`:
  - Manual **Trigger Update** button that checks GitHub Releases immediately and downloads/installs with live progress %.

### H. Advanced Instant-Transfer Backup v2 (`kaizenmanas-backup-v2`)
- `app/src/main/java/me/rerere/rikkahub/data/sync/BackupManager.kt` & `SecretVault.kt`:
  - Exports & restores Settings, DB, portable SecretVault/`.env` (re-encrypted into target device's Android Keystore on restore), SharedPreferences, KaizenAgentHub, Obsidian vaults, Workspace project files + `.env` (skipping `_shared_linux`), skills, fonts, images, drafts, with SHA-256 manifest.

---

## 4. User Preferences & Next Backlog
- **Communication**: Direct, execution-focused, zero filler.
- **Deliverables**: Deliver only **1** APK zip when sharing builds (never 2 zips).
- **Upcoming / Deferred Ideas**:
  1. **Deeper UI Redesign**: Continue upgrading remaining secondary pages (`HomePage.kt`, `ChatDrawer.kt`, `WorkspaceDetailPage.kt`, `HistoryPage.kt`, `BackupPage.kt`) to AMOLED Glass v2 with custom micro-animations.
  2. **HiddenCloud Mode (Deferred)**: Revisit background cloud/hidden execution mode later when user is ready.
  3. **GitHub Releases CI**: Optional GitHub Actions workflow to auto-build & attach APKs to Releases so the built-in **Trigger Update** & IST Auto-Update always find the latest `.apk` asset automatically!
