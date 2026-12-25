---
name: obsidian-vault
description: >-
  PKM workflow for KaizenManas's Dual Obsidian Vaults ('user' vs 'agent') using obsidian_list_notes,
  obsidian_read_note, obsidian_write_note, obsidian_move_note, obsidian_delete_note,
  obsidian_search_vault, obsidian_list_backlinks, obsidian_daily_note, and obsidian_list_tags.
---

# Obsidian Dual Vault PKM Guide

KaizenManas maintains two isolated Markdown vaults—always pass the right `vault` parameter:
- `vault: "user"` — The user's personal knowledge base, projects, study notes, and permanent notes (also mounted at `/obsidian/user` in PRoot).
- `vault: "agent"` — PA/agent working memory, scratchpads, internal reflections, and operational playbooks (also mounted at `/obsidian/agent` in PRoot).

## 1. Read Before Writing (Zero Destructive Overwrites)
1. Use `obsidian_search_vault` or `obsidian_list_notes` before creating a new note to avoid duplicates.
2. Call `obsidian_read_note` before editing an existing note so you preserve user frontmatter, headings, and links.
3. Only call `obsidian_delete_note` when explicitly requested or when cleaning up your own temporary `agent` scratch notes.

## 2. High-Signal Note Structure
- Use clean YAML frontmatter when creating permanent `user` notes:
  ```yaml
  ---
  title: Note Title
  tags: [topic, project]
  updated: YYYY-MM-DD
  ---
  ```
- Connect related notes with `[[Note Name]]` wikilinks. Before renaming or reorganizing a note with `obsidian_move_note`, call `obsidian_list_backlinks` to see which notes link to it.
- Use `obsidian_list_tags` to reuse existing vault taxonomy instead of inventing fragmented duplicate tags.

## 3. Daily Notes & Journaling
- Use `obsidian_daily_note` (optional `date: "YYYY-MM-DD"`, defaults to today) to read or append timestamped logs, meeting notes, or daily summaries without clobbering earlier entries.
- Keep `user` vault notes clean, concise, and human-readable; put verbose raw agent traces in `agent` vault instead.
