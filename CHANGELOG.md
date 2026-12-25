## v1.0.0-alpha20 (2026-12-25)

### OpenMuse + Kawaii AMOLED Glass & Companion Overhaul
- **Tool-Based Model Assignment**: Added `list_available_models` and `configure_agent_model` tools in `KaizenHarnessTools.kt` so PA can inspect configured models and assign them to any single agent or in bulk (`"all_leads"` / `"all"`).
- **Real Visible Agent DMs**: Upgraded `send_agent_dm` to persist actual DM + acknowledgment message nodes directly into the target agent's conversation thread so agent-to-agent DMs appear live in each agent's DM chat.
- **Cute Animated Agent Avatar (`CuteAgentAvatar`)**: Replaced the Material 3 beating-heart `ContainedLoadingIndicator` in `ChatList` and `ChatDrawer` with an expressive AI-circle companion supporting animated states: `IDLE`/`THINKING` (blinking/scanning eyes + pastel halo), `CALLING_TOOL` (glowing handset + ringing arcs), `RUNNING_TERMINAL` (glowing mini computer + typing paws), and `SPEAKING` (lip-sync mouth + sparkles).
- **Always-Available Grok-Style STT**: Added an always-visible on-device `SpeechRecognizer` mic pill (`GrokOnDeviceSttButton`) with live partial transcript streaming and pulsing pastel waveform bars when no cloud ASR is configured, and removed dead `HiddenCloudQuickPill` code.
- **Snappable & Expandable Floating TTS Pill**: Replaced the oversized bottom TTS bar (which overlapped `ChatInput`) with a compact floating pill anchored at `TopEnd` that expands on tap to show a live `ButterCream` spoken-text highlight banner, with per-message `speakingMessageId` scoping in `ChatMessageActions.kt`.
- **Rich Color-Coded AI Markdown**: Upgraded `MaterialMarkdown` on AMOLED dark mode with pastel color-coded headings (`SakuraPink`, `LavenderMist`, `SkyCloud`, `MintMacaron`, `PeachButter`), tinted inline code chips, `LavenderMist` links and quote bars, and `SakuraPink` list markers.
- **1-Tap Searchable Settings & Browser Automation Page**: Added a pinned `KawaiiGlassTextField` search bar to `SettingPage`, promoted Kawaii Theme Studio, Chat UI & Typography, Network & Proxy, and a new **Browser & Automation** page (`SettingAutomationPage`) with 1-tap deep links for Android Accessibility (`KaizenManas Phone Use`), Display Over Other Apps, Lemur Browser status, and Auto-Approve toggle. Removed dead `QQ_GROUPS` and `Cookie9Sided`.

## v1.0.0-alpha19 (2026-12-25)

### Kawaii AMOLED Glass UI Overhaul
- Added `KawaiiAmoledTokens` pure `#000000` AMOLED glass palette (SakuraPink, LavenderMist, SkyCloud, MintMacaron, PeachButter, ButterCream, BerryRose) with top-lit borders and frosted glass surfaces.
- Upgraded `CardGroup`, `CardGroupIcon`, `CardGroupValue`, and `BackButton` with soft press-squish animations, glowing pastel section dots, `KawaiiSwitch` bouncy toggles, and `KawaiiGlassTextField`.
- Fixed `CardGroupIcon` hardcoded tint bug so icons properly reflect their pastel accent colors.
- Enabled bundled `GoogleSansFlex` emphasized typography in `Type.kt`.
- Added `KawaiiAuraAvatar` (breathing pastel aura halo + rotating sweep ring + orbiting sparkles) on `AssistantDetailPage` replacing `Cookie12Sided`.
- Upgraded `KaizenAgentProfilePermissions` with SkyCloud `.venv` pill, color-coded `RO`/`ASK`/`RW` & API key policy pills, leading icons on Lead Agent & Pin to Top Showcase, and `KawaiiSwitch` toggles.
- Optimized `CuteAgentAvatar` by reading animation states inside `Canvas` draw scope and added rosy blush dots.

### Critical & High Bug Fixes
- Added missing `REQUEST_INSTALL_PACKAGES` permission to `app/src/github/AndroidManifest.xml` for in-app APK updates.
- Fixed `ChatListOverlays` `IllegalArgumentException` crash when tapping scroll-to-bottom on an empty list.
- Fixed `ChatList` share multi-select to match messages by stable `id` instead of structural `indexOf`.
- Fixed `FilesPicker` `AttachmentGrid` potential `chunked(0)` crash on empty action list.
- Fixed `HomePage` `abs(seed.hashCode())` crash on `Int.MIN_VALUE`.
- Fixed `AvatarShape` unconditional infinite animation leak when not loading.
- Fixed `SecretVault` `prepareShellCommand` to fail closed (`ASK_EACH_TIME`) for unconfigured secrets.
- Fixed `BackupManager` shared prefs name typo (`chat_floating_window_prefs` -> `chat_floating_window`).

### Branding Cleanup
- Updated default User-Agent (`SettingPreferencesNetworkPage`, `DataSourceModule`) to `KaizenManas-Android/`.
- Updated `PhoneUseTool`, `McpOAuthCoordinator`, and `NsdServiceRegistrar` user-facing defaults from `RikkaHub` to `KaizenManas`.

# KaizenManas Advanced — Changelog

All notable changes to **KaizenManas Advanced** (`com.niplex.kaizenmanas`) are tracked here chronologically.

## v1.0.0-alpha18 — 2026-12-25
- **10+ Specialist Subagents Out of the Box**: Expanded default swarm roster to 11 built-in agents (`@pa` + 10 specialist subagents: `@coder`, `@researcher`, `@designer`, `@debugger`, `@planner`, `@analyst`, `@writer`, `@devops`, `@github`, `@youtube`), auto-seeded on upgrade.
- **Settings: Connect User & Agent Obsidian Vaults**: Added folder-picker buttons in Settings to link custom User Obsidian Vault and Agent Obsidian Vault folders (wired into both Obsidian tools and PRoot `/obsidian/user` + `/obsidian/agent` mounts).
- **Settings & About: Trigger Update**: Added one-tap **Trigger Update** button checking GitHub Releases and downloading/installing immediately with live progress.
- **PA Workspace & Vault Request Tool (`request_workspace_or_vault`)**: `@pa` can ask the user (always approval-gated, even in Auto Mode) to create a new Linux Workspace or initialize/connect a User or Agent Obsidian Vault.
- **AMOLED Glass v2 UI Redesign**: Upgraded `CardGroup` squircle accent icons & 22dp frosted glass cards across all screens, redesigned the Agent Swarm roster with tier badges and `@username` handles, refined top bar capsules, and replaced legacy RikkaHub QQ/Discord links with GitHub.
- **Removed `Cloud` (HiddenCloud) Pill** from the chat input bar (deferred for later).
- **Removed `▸ Expand` / `▾` Message Collapse Button** so chat messages always render in full and never collapse/hide chats.
- **Fixed Duplicate Conversation Map in 3-Dot `⋮` Menu**: Top bar outline icon opens Conversation Map; 3-dot menu now offers **Clear screen**, **Export**, and **Delete**.
- **Public Repository**: Made `Aj-Niplex/KaizenManas-Advanced` public on GitHub.

## v1.0.0-alpha17 — 2026-12-25
- **Advanced Instant-Transfer Backup v2 (`kaizenmanas-backup-v2`)**: Exports & restores everything in one zip — Settings, Chats/Memory DB, portable **Secret Vault & `.env` variables** (auto re-encrypted into target device's Android Keystore on restore), SharedPreferences, Kaizen Agent Hub org/DMs/todos, Obsidian dual-vaults (`user/` & `agent/`), all Workspace project files & `.env` (skipping `_shared_linux` OS binaries), custom skills, fonts, generated images, and chat drafts, with SHA-256 manifest verification and full v1 backward compatibility.
- **Complete KaizenManas Rebrand & Cleanup**: Rewrote `README.md` for KaizenManas Advanced (removed legacy RikkaHub READMEs), removed "Migrate from DeepSeek" & SiliconFlow referral promos from Quick Start, fixed About License link to `blob/main/LICENSE`, renamed backup archives to `kaizenmanas_backup_*.zip`, and bumped `versionCode` to `17`.
- **Background Rootfs Download**: Added `RootfsDownloadForegroundService` + app-scoped `RootfsDownloadManager` with live Android notification progress bar so rootfs downloads and extraction continue safely when leaving the screen or minimizing the app.
- **Auto Mode (1-Tap Pill)**: Added `autoApproveTools` setting + 1-tap `Auto` pill in `ChatInput` to skip repetitive approval popups on routine file edits, shell commands, Obsidian notes, calendar, and MCP tools while keeping `ask_user` and Vault secret mutations protected.
- **HiddenCloud Mode (1-Tap `Cloud` Pill)**: Added `hiddenCloudMode` setting with device RAM/CPU check + foreground keep-alive notifications so AI tasks keep running in the background while you use other apps.
- **Cute Animated Agent Avatar**: Added `CuteAgentAvatar` with blinking/scanning eyes and a tiny glowing laptop + animated typing paws when agents are actively working.
- **Lemur Browser Control & Live Agent Mouse Cursor**: Added `lemur_browser_control` tool (targeting Lemur Browser `com.lemurbrowser.exts` for Chrome extension support on Android), `browser-automation` built-in skill, and `AgentCursorOverlay` showing a live glowing mouse pointer + click ripple on screen.
- **Twice-Daily IST Auto-Update Window**: Added `KaizenUpdateWindowManager` checking GitHub Releases at 12:00 PM IST & 12:00 AM IST—shows a maintenance popup during 11:55–12:05 AM/PM IST only when an update exists, notifies AI agents to save a checkpoint and stop cleanly, and triggers APK download/install.

## v1.0.0-alpha16 — 2026-12-25
- **Grok-Style Floating AMOLED TTS Pill**: Redesigned `TTSController` into a centered frosted dark glass pill (`#161619`) above the input bar with Play/Pause, -15s/+15s seek, speed capsule (`0.75x`–`2x`), live elapsed timer, close button, and bottom progress bar.
- **8 Default Built-in System Skills**: Shipped and auto-enabled `workspace-terminal`, `secret-vault-and-api`, `kaizen-org-hierarchy`, `obsidian-vault`, `web-research-and-memory`, `media-charts-and-device`, `youtube-and-github-workflows`, and `skill-creator`.

## v1.0.0-alpha15 — 2026-12-25
- **Shared Global Linux Rootfs**: All local workspaces now share one global `_shared_linux` rootfs (download once, reuse across unlimited workspaces with isolated `/workspace` directories), with automatic migration of legacy per-workspace rootfs and safe workspace deletion.

## v1.0.0-alpha14 — 2026-12-24
- Strict 3-tier DM routing & `hopDepth <= 4` enforcement, atomic HoD `@username` deduplication, and AMOLED `#141416` frosted glass across 6 remaining secondary screens/sheets.

## v1.0.0-alpha13 — 2026-12-24
- Host-side `vault_http_request` tool with `{{secret:ALIAS}}` injection, localized `KaizenManas` app name rebrand across all locales, and `ChatDrawer` dark-mode cleanup.

## v1.0.0-alpha12 — 2026-12-24
- AMOLED frosted dark glass across provider/home/UI settings sheets, user approval gates on `save_secret`/`delete_secret`, policy resolver, and redacted background shell logs.

## v1.0.0-alpha11 — 2026-12-24
- Word-boundary Vault env matching, mandatory Vault approval gates, canonical custom terminal root security checks, HoD department scoping, AMOLED `ChatDrawer`/`ChatInput`, and "KaizenManas Phone Use" rebrand.

## v1.0.0-alpha10 — 2026-12-24
- Clear Screen header/collapse polish, frosted `ChainOfThought` & `KaizenToolRunTimelineRow`, escalation tier gating & anti-self-approval, `obsidian_daily_note` & `obsidian_list_tags`.

## v1.0.0-alpha6 → v1.0.0-alpha9 — 2026-12-24
- Connected `Aj-Niplex/kaizen-ubuntu-rootfs` ARM64 max rootfs preset, global AMOLED `#000000` + `#141416` dark glass theme, PRoot bind-mounts for Dual Obsidian Vaults (`/obsidian/user`, `/obsidian/agent`), and Obsidian move/backlinks PKM tools.

## v1.0.0-alpha1 → v1.0.0-alpha5 — 2026-12-24
- Decoupled KaizenManas (`com.niplex.kaizenmanas`), 3-tier org hierarchy (`@pa` → HoDs → Tier-3 Subordinates), Claude-style AMOLED chat UI, Clear Screen reading mode, custom terminal root, and Groq Whisper STT.
