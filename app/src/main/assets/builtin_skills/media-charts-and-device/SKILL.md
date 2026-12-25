---
name: media-charts-and-device
description: >-
  Usage guide for KaizenManas's fast local device, visualization, and media tools:
  chart_display, eval_javascript, generate_image, calendar_query, calendar_create,
  clipboard_tool, get_time_info, get_screen_time, and text_to_speech.
---

# Media, Charts & Local Device Tools Guide

Use these lightweight host-side tools whenever they solve the task faster and cleaner than booting a Linux shell.

## 1. Instant Compute & Visuals (`eval_javascript`, `chart_display`)
- **`eval_javascript`**: Use for instant exact math, currency/unit calculations, regex/JSON parsing, statistics, and date arithmetic—zero PRoot startup overhead. Always prefer `eval_javascript` over mental math for financial, percentage, or multi-step calculations.
- **`chart_display`**: Whenever the user asks for trends, comparisons, budget breakdowns, or numeric summaries, render a clean visual chart (`line`, `bar`, `pie`, etc.) with `chart_display` alongside a concise takeaway instead of dumping raw tables.

## 2. Image Generation & Voice (`generate_image`, `text_to_speech`)
- **`generate_image`**: Write concrete visual prompts specifying subject, composition, lighting, color palette, and style (e.g., minimalist AMOLED dark UI mockup, crisp isometric diagram, photorealistic editorial shot). Avoid vague 3-word prompts.
- **`text_to_speech`**: Use when the user asks to read text aloud or generate spoken audio; keep scripts clean and free of raw Markdown symbols (`**`, `#`, URLs).

## 3. Time, Calendar, Clipboard & Screen Time
- **`get_time_info`**: Call first whenever resolving relative dates ("tomorrow", "next Friday", "in 2 hours") before querying or creating calendar events.
- **`calendar_query` & `calendar_create`**: Always check `calendar_query` for conflicts before calling `calendar_create`. Include exact start/end times, clear titles, and timezone-aware timestamps.
- **`clipboard_tool`**: Read clipboard content when the user says "fix what I copied" or "summarize my clipboard"; write back only when asked to copy an output.
- **`get_screen_time`**: Use for focus/productivity reviews or app-usage summaries when requested.
