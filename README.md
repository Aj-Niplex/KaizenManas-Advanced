<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="KaizenManas Advanced Logo" width="110" />

# KaizenManas Advanced

**Pure AMOLED multi-agent Android OS with shared Linux terminal, browser automation, and instant-transfer backups.**

[![Version](https://img.shields.io/badge/version-v1.0.0--alpha17-000000?style=flat-square&logo=android&logoColor=white)](https://github.com/Aj-Niplex/KaizenManas-Advanced/releases)
[![Platform](https://img.shields.io/badge/platform-Android%2011%2B%20(ARM64)-141416?style=flat-square)](https://github.com/Aj-Niplex/KaizenManas-Advanced/releases)
[![Rootfs](https://img.shields.io/badge/linux-Ubuntu%2024.04%20Shared%20Rootfs-141416?style=flat-square&logo=ubuntu&logoColor=white)](https://github.com/Aj-Niplex/kaizen-ubuntu-rootfs)
[![License](https://img.shields.io/badge/license-AGPL--3.0-141416?style=flat-square)](LICENSE)

[Features](#-key-features) · [Architecture](#-architecture) · [Quick Start](#-quick-start) · [Backup Format v2](#-instant-transfer-backup-v2) · [Changelog](CHANGELOG.md)

</div>

---

## ✨ Key Features

- **Pure AMOLED + Frosted Glass UI**: Built on `#000000` true black and `#141416` frosted glass surfaces with Clear Screen reading mode and a Grok-style floating TTS pill (`15s` rewind/forward, speed toggle, elapsed timer).
- **Shared Global Linux Rootfs**: Download the `kaizen-ubuntu-24.04-arm64-max` environment once (~498 MB) into `_shared_linux` and share Python, Node, Git, Go, and CLI tools across unlimited isolated workspaces with zero duplicate storage.
- **Background Downloads & HiddenCloud Mode**: Rootfs downloads run in an Android foreground service with live progress notifications, while 1-tap **HiddenCloud** keeps AI tasks running in the background when device specs allow.
- **Auto Mode & Cute Animated Agents**: Toggle **Auto** to approve routine file edits, terminal runs, Obsidian notes, and MCP tools automatically (while keeping secrets and `ask_user` protected), accompanied by cute animated agents with blinking/scanning eyes and a glowing mini computer.
- **Lemur Browser Automation + Visual Agent Cursor**: Control Lemur Browser (`com.lemurbrowser.exts`) with full Chrome extension support on Android, paired with a live floating mouse cursor, click ripples, and action badge so you can watch every step.
- **9 Built-in System Skills & Encrypted Secret Vault**: Ships with preloaded skills (`workspace-terminal`, `browser-automation`, `secret-vault-and-api`, `kaizen-org-hierarchy`, `obsidian-vault`, `web-research-and-memory`, `media-charts-and-device`, `youtube-and-github-workflows`, `skill-creator`) and Android Keystore-backed secret injection (`$ALIAS` / `{{secret:ALIAS}}`).
- **Twice-Daily IST Auto-Update Window**: Silently checks GitHub Releases for `12:00 PM IST` and `12:00 AM IST` updates—showing nothing when up to date, and prompting a safe agent checkpoint + install popup during `11:55–12:05 IST` when a new build is ready.

---

## 🏗️ Architecture

```mermaid
flowchart TB
    UI["KaizenManas AMOLED UI\n(Chat · Grok TTS · Auto · HiddenCloud · Cute Agents · Visual Cursor)"]
    Hub["Kaizen Agent Hub\n(3-Tier Org Hierarchy · Agent DMs · Delegations · Checkpoints)"]
    Tools["Local & Agent Tools\n(9 Built-in Skills · Secret Vault · Lemur Browser · Obsidian Dual-Vault)"]
    WS["Workspace Engine (PRoot)\n(Shared _shared_linux Ubuntu 24.04 · Per-Workspace Isolated Files & .env)"]
    Sync["Backup v2 & IST Updater\n(Instant-Transfer Archive · Keystore Re-Encryption · GitHub Releases)"]

    UI --> Hub
    UI --> Tools
    Hub --> Tools
    Tools --> WS
    UI --> Sync
    Tools --> Sync
```

---

## 🚀 Quick Start

### Install APK (ARM64 Android)

1. Download the latest `KaizenManas-Advanced-v*.apk` from [GitHub Releases](https://github.com/Aj-Niplex/KaizenManas-Advanced/releases).
2. Install on Android 11+ (ARM64-v8a).
3. Open **Quick Start** to add your BYOK provider (Gemini, OpenAI, Anthropic, or OpenRouter) and select a default model.
4. Open **Workspaces** and tap download once to install the shared Ubuntu 24.04 environment in the background.

### Build from Source

**Prerequisites**: JDK 21, Android SDK (API 36), NDK/CMake.

```bash
git clone https://github.com/Aj-Niplex/KaizenManas-Advanced.git
cd KaizenManas-Advanced
./gradlew :app:assembleGithubDebug -x :web:buildWebUi --no-daemon
```

The built APK is output to:
```text
app/build/outputs/apk/github/debug/app-github-arm64-v8a-debug.apk
```

---

## 📦 Instant-Transfer Backup v2

KaizenManas uses a self-contained **`kaizenmanas-backup-v2`** archive (`kaizenmanas_backup_YYYYMMDD_HHMMSS.zip`) so you can move your entire setup to a new device in one tap:

| Archive Entry | Contents |
| :--- | :--- |
| `kaizen_manifest.json` | Format version `2`, app version, item counts, and SHA-256 integrity checksums |
| `settings.json` | Providers, models, assistants, MCP servers, TTS/STT, theme, Auto Mode, HiddenCloud |
| `env_secrets.json` | Portable **Secret Vault & `.env` variables** (auto re-encrypted into target device's Android Keystore on restore) |
| `shared_prefs.json` | Local app & floating window preferences |
| `rikka_hub.db` | Full Room SQLite database (conversations, messages, memories, workspace records) |
| `kaizen_hub/` | Multi-agent org hierarchy, agent groups, DMs, scheduled delegations, todos |
| `obsidian_vaults/` | Both `user/` and `agent/` Obsidian Markdown vaults |
| `workspaces/` | All workspace project files, `.env`, `.bashrc`, scripts (skips `_shared_linux` OS binaries to keep archives fast) |
| `skills/`, `upload/`, `fonts/`, `media_creation/`, `generated_images/`, `chat_drafts/` | Custom skills, uploaded files, fonts, generated media, and drafts |

---

## 📂 Project Structure

```text
KaizenManas-Advanced/
├── app/            # Android UI, Agent Hub, Tools, Secret Vault, Backup v2, IST Updater
├── ai/             # Multi-provider LLM streaming & tool-calling runtime
├── workspace/      # PRoot shared Linux rootfs & isolated workspace manager
├── terminal/       # Native Android terminal emulator (JNI/CMake)
├── speech/         # Grok-style TTS & STT audio controller
├── document/       # Document & PDF parsing utilities
├── search/         # Web search & scraping providers
├── mediagen/       # Image & media generation pipeline
├── CHANGELOG.md    # Chronological release history
└── LICENSE         # AGPL-3.0 License
```

---

## 📄 License

Licensed under the [GNU Affero General Public License v3.0 (AGPL-3.0)](LICENSE).
