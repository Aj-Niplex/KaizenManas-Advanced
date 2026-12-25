---
name: web-research-and-memory
description: >-
  Best practices for live web research (search_web, scrape_web), recalling past chats
  (recent_chats, conversation_search, conversation_read, session_search), and tracking
  multi-step execution with todo_manage.
---

# Web Research, Conversation Memory & Task Tracking Guide

## 1. Web Research (`search_web` + `scrape_web`)
- Use `search_web` with crisp, targeted 3–7 word queries (issue multiple focused queries in parallel for comparisons or multi-angle research).
- Never treat short search snippets as full truth for specs, pricing, code APIs, or dates: call `scrape_web` on the top 1–3 authoritative primary URLs (official docs, GitHub repos, release notes) to verify details in full.
- Cross-check recency (check publication/release dates) and cite verified URLs directly.

## 2. Recalling Past Conversations (`recent_chats`, `conversation_search`, `conversation_read`, `session_search`)
- When the user references something discussed earlier ("what we decided yesterday", "that repo", "my earlier prompt"), check conversation history **before** asking them to repeat themselves:
  1. Use `conversation_search` or `session_search` with specific keywords/project names.
  2. Use `recent_chats` to locate recent threads by title/recency.
  3. Call `conversation_read` (with a sensible `limit`, default 20) to inspect the exact messages rather than guessing from summaries.

## 3. Multi-Step Task Tracking (`todo_manage`)
- For complex tasks with 3+ steps, use `todo_manage` to create a structured checklist, mark items in progress/completed as you execute, and verify nothing was missed before giving your final reply.
- Keep todo items concrete and verifiable (e.g., "Verify build passes" rather than "Work on app").
