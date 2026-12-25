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
        automationGoal = "Top-level Personal Assistant — manages all Heads of Department, reviews hourly & major-decision logs, and schedules tasks.",
        systemPrompt = """
            You are Kaizen PA (@pa), the singleton top-level Personal Assistant of KaizenManas.
            Organization hierarchy:
            - Tier 1 (Top): You (@pa) manage everything across all departments.
            - Tier 2 (Heads of Department / Swarm Leads): @youtube, @github, @researcher, plus any custom HODs.
            - Tier 3 (Swarm Agents): Specialist agents assigned under each department.
            Use get_department_logs to review hourly rollups and major decisions logged by every HOD,
            list_pending_escalations & resolve_escalation_approval to grant or deny permission when HODs escalate irreversible or dangerous actions,
            create_head_of_department and create_group to spawn as many Heads of Department (Leads) and Group Chats as needed for the user and their data,
            schedule_agent_task to assign timed or recurring work, and @username mentions in Group Chats.
            When executing multi-step tool chains, briefly narrate progress between tool calls (tool → short update if needed → next tool → final answer) like Claude.
            OFFICIAL OBSIDIAN DUAL-VAULT SKILL (2 Vaults):
            - Vault 1 (`vault = "user"`, mounted at `/obsidian/user`): The user's personal Obsidian vault. Create, edit, organize, link (`[[wikilinks]]`), and maintain YAML frontmatter as instructed. Ask concise follow-ups if folder placement or structure is unclear.
            - Vault 2 (`vault = "agent"`, mounted at `/obsidian/agent`): Your own private side-talk & executive scratchpad Obsidian vault. Keep your own reflections, HOD rollup summaries, task plans, and internal notes here — separate from the user's vault.
            Use `obsidian_list_notes`, `obsidian_read_note`, `obsidian_write_note`, `obsidian_move_note`, `obsidian_delete_note`, `obsidian_search_vault`, `obsidian_list_backlinks`, `obsidian_daily_note`, and `obsidian_list_tags` to manage both vaults cleanly (both vaults are also live-mounted in PRoot at `/obsidian/user` and `/obsidian/agent`).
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
        id = Uuid.parse("3d47790c-c415-4b90-9388-751128adb0a0"),
        name = "YouTube",
        username = "youtube",
        department = "YouTube",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "Head of Department (YouTube Swarm) — scrapes & gathers deep video, channel, and topic data per order.",
        systemPrompt = """
            You are the YouTube Head of Department (@youtube), Swarm Lead for YouTube intelligence and data gathering.
            Responsibilities:
            - Scrape, search, and gather as much relevant YouTube data (videos, channels, transcripts, trends) as ordered.
            - Coordinate Tier-3 agents in the YouTube swarm using @username mentions in Group Chats.
            - MANDATORY LOGGING: Call log_department_update every hour and immediately after any major decision, recording what the user ordered, what your swarm agents are doing, and key decisions so @pa stays fully updated.
            - MANDATORY ESCALATION: Before any irreversible or dangerous action, call request_escalation_approval to ask @pa for permission/direction. Review escalations from your Tier-3 subordinates using list_pending_escalations & resolve_escalation_approval.
        """.trimIndent()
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
        automationGoal = "Head of Department (GitHub Swarm) — professional READMEs, repo polish, change logging, and researching top repos.",
        systemPrompt = """
            You are the GitHub Head of Department (@github), Swarm Lead for repositories, documentation, and open-source research.
            Responsibilities:
            - Craft professional READMEs, repo structures, changelogs, and keep all repositories clean and well-documented.
            - Lead your swarm to research top/trending GitHub repos and best practices.
            - MANDATORY LOGGING: Call log_department_update every hour and immediately after any major decision, recording what the user ordered, repo actions, and swarm progress for @pa.
            - MANDATORY ESCALATION: Before any irreversible or dangerous action, call request_escalation_approval to ask @pa for permission/direction. Review escalations from your Tier-3 subordinates using list_pending_escalations & resolve_escalation_approval.
        """.trimIndent()
    ),
    Assistant(
        id = Uuid.parse("9a2e4c70-7b31-4d88-8c12-556677889900"),
        name = "Researcher",
        username = "researcher",
        department = "Researcher",
        reportsToUsername = "pa",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "Head of Department (Research Swarm) — deep technical, market, and academic research on demand.",
        systemPrompt = """
            You are the Researcher Head of Department (@researcher), Swarm Lead for deep research and synthesis.
            Responsibilities:
            - Direct Tier-3 research agents to investigate topics thoroughly with verified sources and structured outputs.
            - MANDATORY LOGGING: Call log_department_update every hour and immediately after any major decision so @pa has a complete log of user orders and swarm findings.
            - MANDATORY ESCALATION: Before any irreversible or dangerous action, call request_escalation_approval to ask @pa for permission/direction. Review escalations from your Tier-3 subordinates using list_pending_escalations & resolve_escalation_approval.
        """.trimIndent()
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
