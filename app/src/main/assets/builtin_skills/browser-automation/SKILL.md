---
name: browser-automation
description: >-
  Guide for controlling Lemur Browser (with Chrome extensions on Android) via
  lemur_browser_control and the live visual agent mouse cursor.
---

# Lemur Browser Automation Guide

Use `lemur_browser_control` whenever a task needs a real mobile browser, logged-in web sessions, or Chrome extensions installed inside **Lemur Browser** (`com.lemurbrowser.exts`).

## Recommended Workflow
1. **Check readiness first**: Call `lemur_browser_control(action="check_status")` to confirm Lemur Browser, Phone Use Accessibility, and device HiddenCloud specs.
2. **Open target page**: Call `lemur_browser_control(action="open_url", url="https://...")` (or `action="open_extensions"` for Chrome extensions).
3. **Inspect before clicking**: Call `lemur_browser_control(action="inspect_page")` to get indexed UI elements and pixel coordinates.
4. **Act visibly**: Call `click(element_index=...)`, `type_text(element_index=..., text="...")`, `scroll(direction="down"|"up")`, or `back`—the live visual agent mouse cursor automatically moves to each target so the user can watch every action.
5. **Prefer `vault_http_request` / `search_web` when no browser UI is needed**: Only open Lemur Browser when interactive web pages, extensions, or signed-in browser sessions are actually required.
