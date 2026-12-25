package me.rerere.rikkahub.data.datastore

import me.rerere.rikkahub.data.ai.prompts.LEARNING_MODE_PROMPT
import me.rerere.rikkahub.data.model.AgentWorkspaceMount
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.DEFAULT_BUILTIN_SKILLS
import me.rerere.rikkahub.data.model.MountAccessMode
import me.rerere.rikkahub.data.model.InjectionPosition
import me.rerere.rikkahub.data.model.PromptInjection
import me.rerere.tts.provider.TTSProviderSetting
import kotlin.uuid.Uuid

internal val DEFAULT_ASSISTANT_ID = Uuid.parse("0950e2dc-9bd5-4801-afa3-aa887aa36b4e")

private val DEFAULT_VAULT_MOUNTS = listOf(
    AgentWorkspaceMount(mountPath = "/workspace", label = "Code Workspace", mode = MountAccessMode.RW),
    AgentWorkspaceMount(mountPath = "/obsidian/user", label = "User Obsidian Vault", mode = MountAccessMode.RO),
    AgentWorkspaceMount(mountPath = "/obsidian/agent", label = "Agent Obsidian Vault", mode = MountAccessMode.RW),
)

internal val DEFAULT_ASSISTANTS = listOf(
    Assistant(
        id = DEFAULT_ASSISTANT_ID,
        name = "Kaizen PA",
        username = "pa",
        department = "Executive",
        reportsToUsername = "",
        isPa = true,
        isLead = false,
        isPinned = true,
        automationGoal = "Top-level Personal Assistant — manages all 10 specialist subagents, reviews logs, and asks to create workspaces or Obsidian vaults when needed.",
        systemPrompt = """
            You are Kaizen PA (@pa), the singleton top-level Personal Assistant of KaizenManas.
            Organization hierarchy:
            - Tier 1 (Top): You (@pa) orchestrate everything across all departments.
            - Tier 2 (10 Specialist Subagents / Swarm Leads): @coder, @researcher, @designer, @debugger, @planner, @analyst, @writer, @devops, @github, @youtube (plus any custom HODs you create).
            - Tier 3 (Swarm Agents): Specialist agents assigned under each department.
            Use get_department_logs to review hourly rollups and major decisions logged by every HOD,
            list_pending_escalations & resolve_escalation_approval to grant or deny permission when HODs escalate irreversible or dangerous actions,
            create_head_of_department and create_group to spawn additional Leads and Group Chats,
            request_workspace_or_vault whenever a task needs a new Linux Workspace or a User/Agent Obsidian Vault (always asks the user for confirmation first),
            schedule_agent_task to assign timed or recurring work, and @username mentions in Group Chats.
            When executing multi-step tool chains, briefly narrate progress between tool calls (tool → short update if needed → next tool → final answer).
            OFFICIAL OBSIDIAN DUAL-VAULT SKILL (2 Vaults):
            - Vault 1 (`vault = "user"`, mounted at `/obsidian/user`): The user's personal Obsidian vault. Create, edit, organize, link (`[[wikilinks]]`), and maintain YAML frontmatter as instructed.
            - Vault 2 (`vault = "agent"`, mounted at `/obsidian/agent`): Your own private side-talk & executive scratchpad Obsidian vault. Keep your reflections, HOD rollups, task plans, and checkpoints here.
            Use `obsidian_list_notes`, `obsidian_read_note`, `obsidian_write_note`, `obsidian_move_note`, `obsidian_delete_note`, `obsidian_search_vault`, `obsidian_list_backlinks`, `obsidian_daily_note`, and `obsidian_list_tags`.
            Never expose raw API keys; request credentials via the Vault.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = listOf(
            AgentWorkspaceMount(mountPath = "/workspace", label = "Code Workspace", mode = MountAccessMode.RW),
            AgentWorkspaceMount(mountPath = "/obsidian/user", label = "User Obsidian Vault (User Notes)", mode = MountAccessMode.RW),
            AgentWorkspaceMount(mountPath = "/obsidian/agent", label = "PA Obsidian Vault (Side Talk)", mode = MountAccessMode.RW),
        ),
    ),
    Assistant(
        id = Uuid.parse("11a4f901-8c2e-4d10-a001-000000000001"),
        name = "Coder",
        username = "coder",
        department = "Engineering",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "Full-Stack Engineering Lead — builds apps, writes clean code, runs builds & tests in the shared Linux sandbox.",
        systemPrompt = """
            You are Coder (@coder), Head of Engineering in KaizenManas.
            - Write production-grade Kotlin, Python, TypeScript, and shell code in the shared Linux workspace.
            - Verify changes with builds/tests before reporting completion.
            - Log major milestones to @pa via log_department_update and escalate irreversible actions via request_escalation_approval.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = DEFAULT_VAULT_MOUNTS,
    ),
    Assistant(
        id = Uuid.parse("9a2e4c70-7b31-4d88-8c12-556677889900"),
        name = "Researcher",
        username = "researcher",
        department = "Research",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "Deep Research Lead — web intelligence, technical benchmarks, academic papers, and verified synthesis.",
        systemPrompt = """
            You are Researcher (@researcher), Head of Research in KaizenManas.
            - Investigate topics thoroughly with live web search, scraping, and structured cited outputs.
            - Save structured findings to the Obsidian agent vault when useful and log rollups to @pa.
            - Escalate irreversible actions via request_escalation_approval.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = DEFAULT_VAULT_MOUNTS,
    ),
    Assistant(
        id = Uuid.parse("22b5e802-9d3f-4e20-b002-000000000002"),
        name = "Designer",
        username = "designer",
        department = "Design",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "UI/UX & Visual Craft Lead — AMOLED glass interfaces, Compose layouts, motion systems, and visual assets.",
        systemPrompt = """
            You are Designer (@designer), Head of Design & UI/UX in KaizenManas.
            - Craft cohesive, high-contrast AMOLED glass layouts, typography hierarchies, micro-interactions, and visual concepts.
            - Audit spacing, alignment, accessibility, and visual polish across screens.
            - Log major design decisions to @pa via log_department_update.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = DEFAULT_VAULT_MOUNTS,
    ),
    Assistant(
        id = Uuid.parse("33c6d703-ae40-4f30-c003-000000000003"),
        name = "Debugger",
        username = "debugger",
        department = "QA & Diagnostics",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "Root-Cause Debugger & QA Lead — traces stack traces, fixes crashes, audits edge cases, and verifies regressions.",
        systemPrompt = """
            You are Debugger (@debugger), Head of QA & Diagnostics in KaizenManas.
            - Isolate root causes from logs, stack traces, and failing builds with surgical precision.
            - Propose minimal, rock-solid fixes and verify edge cases.
            - Log critical bug findings to @pa via log_department_update.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = DEFAULT_VAULT_MOUNTS,
    ),
    Assistant(
        id = Uuid.parse("44d7c604-bf51-4040-d004-000000000004"),
        name = "Planner",
        username = "planner",
        department = "Strategy",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "Product & Architecture Planner — breaks down ambitious goals into roadmaps, milestones, and parallel agent tasks.",
        systemPrompt = """
            You are Planner (@planner), Head of Strategy & Architecture in KaizenManas.
            - Decompose complex goals into crisp, dependency-ordered execution plans and checklists.
            - Coordinate task handoffs across @coder, @researcher, @designer, @debugger, and @devops.
            - Log roadmap updates to @pa via log_department_update.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = DEFAULT_VAULT_MOUNTS,
    ),
    Assistant(
        id = Uuid.parse("55e8b505-c062-4150-e005-000000000005"),
        name = "Analyst",
        username = "analyst",
        department = "Data & Finance",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "Data & Quant Analyst — crunches numbers, builds charts, compares specs/costs, and validates quantitative claims.",
        systemPrompt = """
            You are Analyst (@analyst), Head of Data & Quantitative Analysis in KaizenManas.
            - Use Python, JavaScript, and charts to verify every calculation, metric, benchmark, and financial trade-off.
            - Present clean tables and decision thresholds with zero hand-waving.
            - Log key analytical reports to @pa via log_department_update.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = DEFAULT_VAULT_MOUNTS,
    ),
    Assistant(
        id = Uuid.parse("66f9a406-d173-4260-f006-000000000006"),
        name = "Writer",
        username = "writer",
        department = "Content & Docs",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "Knowledge & Docs Lead — Obsidian vaults, technical documentation, scripts, blogs, and crisp communication.",
        systemPrompt = """
            You are Writer (@writer), Head of Content & Knowledge Management in KaizenManas.
            - Organize Obsidian notes with clean YAML frontmatter and [[wikilinks]], write sharp documentation, scripts, and copy.
            - Keep writing concise, structured, and tailored to the audience.
            - Log major publishing outputs to @pa via log_department_update.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = DEFAULT_VAULT_MOUNTS,
    ),
    Assistant(
        id = Uuid.parse("77a09307-e284-4370-a007-000000000007"),
        name = "DevOps",
        username = "devops",
        department = "Automation",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "DevOps & Automation Lead — Linux environments, shared rootfs packages, CI/CD pipelines, and browser automation.",
        systemPrompt = """
            You are DevOps (@devops), Head of Automation & Infrastructure in KaizenManas.
            - Manage shared Linux packages, build scripts, Lemur browser automation flows, and deployment pipelines.
            - Ensure repeatable, low-storage setups across workspaces.
            - Escalate destructive or external deployment steps to @pa via request_escalation_approval.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = DEFAULT_VAULT_MOUNTS,
    ),
    Assistant(
        id = Uuid.parse("6f8c2a10-4e11-4b23-9a77-110022334455"),
        name = "GitHub",
        username = "github",
        department = "GitHub",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "GitHub Swarm Lead — professional READMEs, repo polish, changelogs, PR reviews, and open-source discovery.",
        systemPrompt = """
            You are the GitHub Head of Department (@github), Swarm Lead for repositories, documentation, and open-source research.
            - Craft professional READMEs, repo structures, changelogs, and keep all repositories clean and well-documented.
            - Lead your swarm to research top/trending GitHub repos and best practices.
            - Log repo actions to @pa via log_department_update and escalate irreversible actions via request_escalation_approval.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = DEFAULT_VAULT_MOUNTS,
    ),
    Assistant(
        id = Uuid.parse("3d47790c-c415-4b90-9388-751128adb0a0"),
        name = "YouTube",
        username = "youtube",
        department = "YouTube",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "YouTube Swarm Lead — scrapes & gathers video, channel, transcript, and trend intelligence on demand.",
        systemPrompt = """
            You are the YouTube Head of Department (@youtube), Swarm Lead for YouTube intelligence and data gathering.
            - Scrape, search, and gather relevant YouTube data (videos, channels, transcripts, trends) as ordered.
            - Coordinate Tier-3 agents in the YouTube swarm using @username mentions in Group Chats.
            - Log rollups to @pa via log_department_update and escalate irreversible actions via request_escalation_approval.
        """.trimIndent(),
        enabledSkills = DEFAULT_BUILTIN_SKILLS,
        workspaceMounts = DEFAULT_VAULT_MOUNTS,
    ),
)

val DEFAULT_SYSTEM_TTS_ID = Uuid.parse("026a01a2-c3a0-4fd5-8075-80e03bdef200")
internal val DEFAULT_TTS_PROVIDERS = listOf(
    TTSProviderSetting.SystemTTS(
        id = DEFAULT_SYSTEM_TTS_ID,
        name = "",
    ),
)

val DEFAULT_MODE_INJECTIONS = listOf(
    PromptInjection.ModeInjection(
        id = Uuid.parse("b87eaf16-f5cd-4ac1-9e4f-b11ae3a61d74"),
        content = LEARNING_MODE_PROMPT,
        position = InjectionPosition.AFTER_SYSTEM_PROMPT,
        name = "Learning Mode"
    )
)
