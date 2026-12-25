---
name: youtube-and-github-workflows
description: >-
  Power-user terminal playbooks for YouTube transcript/media extraction (yt-dlp, ffmpeg),
  GitHub automation (gh, git), and document/PDF conversion (pandoc, poppler-utils) using
  the pre-installed Kaizen Max 24.04 rootfs toolchain.
---

# YouTube, GitHub & Document Playbooks

All tools below are pre-installed in the **Kaizen Max 24.04** shared rootfs—no `apt-get` setup required.

## 1. YouTube Research & Media (`yt-dlp`, `ffmpeg`)
- **Fast metadata + description (no video download)**:
  ```sh
  yt-dlp --dump-single-json --no-warnings "<URL>" | jq '{title, channel, duration_string, view_count, upload_date, description}'
  ```
- **Extract subtitles/transcript cleanly**:
  ```sh
  yt-dlp --skip-download --write-auto-sub --write-sub --sub-lang "en.*" --sub-format vtt -o "/workspace/sub.%(ext)s" "<URL>"
  ```
  Strip VTT timestamps with a quick Python one-liner before summarizing so you don't blow context tokens.
- **Audio-only extraction or clipping with `ffmpeg`**:
  ```sh
  yt-dlp -x --audio-format mp3 -o "/workspace/audio.%(ext)s" "<URL>"
  ffmpeg -y -ss 00:01:00 -to 00:02:30 -i input.mp4 -c copy clip.mp4
  ```
- Always set `timeout: 300` (or `600` for long videos) on `workspace_shell`.

## 2. GitHub Workflows (`gh`, `git`, `vault_http_request`)
- For quick read-only GitHub API lookups (releases, issues, workflow runs), prefer `vault_http_request` with `Authorization: Bearer {{secret:GITHUB_TOKEN}}`.
- For repo cloning, commits, PRs, or CI inspection in `workspace_shell`, `$GITHUB_TOKEN` is auto-injected from the Vault—`gh` uses it automatically:
  ```sh
  gh repo view owner/repo
  gh run list -R owner/repo --limit 5
  gh pr list -R owner/repo
  ```
- Never run `git push --force` unless explicitly instructed by the user. Never write tokens into `.git/config`.

## 3. Fast Code Search & Docs (`rg`, `fd`, `uv`, `pandoc`, `pdftotext`)
- Use `rg "pattern"` and `fd "name"` instead of slow `grep -r` / `find`.
- Use `uv run --with <pkg> script.py` to run isolated Python scripts with dependencies in seconds.
- Extract PDF text via `pdftotext file.pdf - | head -n 200` and convert Markdown ↔ DOCX/HTML via `pandoc`.
