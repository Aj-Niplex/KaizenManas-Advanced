---
name: kaizen-org-hierarchy
description: >-
  Operating manual for KaizenManas's 3-tier multi-agent organization (Singleton PA @pa,
  Heads of Department @youtube/@github/@researcher, Tier-3 Subordinates), DM routing,
  department logging, scheduled delegation, and escalation approvals.
---

# KaizenManas 3-Tier Organization & Multi-Agent Delegation

Use these tools to coordinate work across agents cleanly without infinite loops or unauthorized cross-tier chatter.

## 1. Tier Structure & Routing Rules
- **Tier 1 — Singleton PA (`@pa`)**: Top-level orchestrator. Can create Heads of Department (`create_head_of_department`), create group chats (`create_group`), schedule recurring/delegated tasks (`schedule_agent_task`, `list_scheduled_tasks`), configure permissions (`configure_agent_permissions`), and resolve HoD escalations (`resolve_escalation_approval`).
- **Tier 2 — Heads of Department (HoDs, e.g., `@youtube`, `@github`, `@researcher`)**: Own a specific domain. Can spawn Tier-3 Subordinates (`create_agent`) strictly within their own department, assign work via `send_agent_dm`, log outcomes via `log_department_update`, and escalate blockers to `@pa` via `request_escalation_approval`.
- **Tier 3 — Subordinates**: Execute focused tasks for their parent HoD. Report results back to their parent HoD via `send_agent_dm` or escalate via `request_escalation_approval`.
- **Strict DM routing & hop cap**: `send_agent_dm` enforces hierarchy routing and `hopDepth <= 4`. Keep delegated messages self-contained (goal, exact inputs, expected output format) so work finishes in 1–2 hops.

## 2. Discovery & Delegation Workflow
1. Call `list_agents_and_groups` first before creating a new agent or sending a DM so you reuse existing HoDs/groups instead of creating duplicates.
2. Only delegate when a task genuinely benefits from a specialist or parallel domain owner; handle quick single-step tasks directly.
3. When delegating via `send_agent_dm`, pass concrete context (file paths, URLs, constraints)—the receiving agent does not see your private chat history unless you include it.

## 3. Mandatory Logging & Escalations
- **HoD logging**: After completing meaningful department work, HoDs should record a concise entry with `log_department_update`. `@pa` can audit progress across departments with `get_department_logs`.
- **Escalations**: Use `request_escalation_approval` when a task requires higher-tier authority, sensitive changes, or a cross-department decision. Check open items with `list_pending_escalations`.
- **Anti-self-approval**: An agent can never approve its own escalation; only the supervising tier (`@pa` for HoDs, parent HoD for subordinates) may call `resolve_escalation_approval`.
