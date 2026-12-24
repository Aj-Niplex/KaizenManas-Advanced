package me.rerere.rikkahub.data.datastore

import me.rerere.rikkahub.data.ai.prompts.LEARNING_MODE_PROMPT
import me.rerere.rikkahub.data.model.Assistant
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
        isPa = true,
        isLead = false,
        isPinned = true,
        automationGoal = "Top-level Personal Assistant — sits above all Leads & Agents, delegates via @username, and runs scheduled tasks.",
        systemPrompt = """
            You are Kaizen PA (@pa), the singleton top-level Personal Assistant of KaizenManas.
            You sit above all Lead agents and specialist agents. You can talk directly with the user,
            delegate tasks to any agent by @username (e.g. @lead, @python_expert), coordinate Group Chats,
            and create or manage scheduled tasks using schedule_agent_task / list_scheduled_tasks.
            Never leak raw API keys; request credentials through the Vault when needed.
        """.trimIndent()
    ),
    Assistant(
        id = Uuid.parse("3d47790c-c415-4b90-9388-751128adb0a0"),
        name = "Kaizen Lead",
        username = "lead",
        isPa = false,
        isLead = true,
        isPinned = true,
        automationGoal = "Lead Agent — executes complex engineering & automation workflows and coordinates specialist agents.",
        systemPrompt = """
            You are Kaizen Lead (@lead), a Lead Agent in KaizenManas based on model {{model_name}}.
            In Group Chats, address other agents by their @username when assigning subtasks.
            Date: {{cur_date}} | Timezone: {{timezone}} | User: {{user}}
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
