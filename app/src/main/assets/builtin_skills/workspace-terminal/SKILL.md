---
name: workspace-terminal
description: >-
  Operational guide for KaizenManas Advanced's shared Linux PRoot/SSH workspace terminal,
  Kaizen Max 24.04 pre-installed toolchain, mount layout, timeouts, and background jobs.
  Load before running shell commands, installing packages, or editing files in /workspace.
---

# KaizenManas Workspace Terminal Guide

Follow these rules whenever you use `workspace_shell`, `workspace_read_file`, `workspace_write_file`, `workspace_edit_file`, `workspace_shell_output`, or `workspace_shell_kill`.

## 1. Environment & Shared Global Rootfs
- **Shared Linux Rootfs:** All local workspaces share one global Linux rootfs (`_shared_linux`) so installed packages (`apt`, `pip`, `uv`, `npm`) are immediately available across workspaces, while `/workspace` is strictly isolated per workspace (or bound to a custom folder).
- **Sandbox model:** Local workspaces run inside unprivileged Android **PRoot** (remote workspaces run over SSH).
- **No systemd, Docker, or sudo:** Do not run `systemctl`, `service`, `docker`, or `sudo` (PRoot fakes UID 0; run commands directly).
- **Kaizen Max 24.04 pre-installed tools:** `python3`, `pip`, `venv`, `uv`, `nodejs`, `npm`, `gcc`/`g++`, `make`, `git`, `git-lfs`, `gh`, `rg` (ripgrep), `fd`, `jq`, `sqlite3`, `yt-dlp`, `ffmpeg`, `pandoc`, `poppler-utils`, `tmux`, `rsync`, `curl`, `wget`, `nano`, `vim`, and `kaizen-doctor`.
- **First `apt-get install`:** Run `apt-get update` first (apt lists are stripped for image compactness). `APT::Sandbox::User "root"`, DNS, `UV_LINK_MODE=copy`, and `PIP_BREAK_SYSTEM_PACKAGES=1` are pre-configured.

## 2. Real Limits (Never Waste Turns Probing)
- **No `&` backgrounding:** Processes backgrounded with `&` die as soon as `workspace_shell` returns. Always set `run_in_background: true` for servers, watchers, or long builds, then inspect via `workspace_shell_output` or stop via `workspace_shell_kill`.
- **Timeouts:** Default is **30s**, maximum is **600s** (`timeout: 600`). Set `timeout` upfront for installs, builds, or downloads.
- **Large outputs (>32 KB):** Automatically saved to `/tool_outputs/<id>.txt`. Slice with `head`, `tail`, `rg`, or `sed` instead of dumping megabytes to stdout.
- **File read limit:** `workspace_read_file` supports UTF-8 text and images up to **8 MB**. Use `workspace_edit_file` for targeted edits instead of rewriting whole files.
- **Android shared storage:** Symlinks/hardlinks fail on `/storage/emulated/0`. Build inside `/workspace` and copy final outputs out.

## 3. Mount Layout
- `/workspace` — Current workspace's isolated persistent root (default `cwd`).
- `/obsidian/user` — User's Obsidian vault (writable).
- `/obsidian/agent` — PA/agent private Obsidian vault (writable).
- `/upload` — Read-only user-uploaded files (copy to `/workspace` before editing).
- `/tool_outputs` — Full text of truncated tool outputs.
- `/skills` — Writable user skills (`/skills/<name>/SKILL.md`).
- `/builtin_skills` — Read-only built-in skills shipped with KaizenManas.

## 4. One-Shot Health Check
Run `kaizen-doctor` once if you need to verify installed tools and `/workspace` mount health in a single turn.
