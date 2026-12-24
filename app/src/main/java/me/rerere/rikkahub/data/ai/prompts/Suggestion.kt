package me.rerere.rikkahub.data.ai.prompts

internal val DEFAULT_SUGGESTION_PROMPT = """
    I will provide you with recent chat content in the `<content>` block between the User and the AI assistant.
    Act as the **User** replying next to the assistant. Generate exactly 3 distinct, high-value follow-up user reply suggestions tailored to the current conversation.

    Output format:
    Output exactly 3 lines. Each line must follow this exact format:
    Short Label ||| Full actionable user prompt.

    Rules:
    1. Separate each suggestion's short label and full prompt with ` ||| ` (spaces around three pipe characters).
    2. Output ONLY the 3 lines—no markdown bullets, numbering, bolding, code fences, or extra commentary.
    3. Use {locale} language.
    4. `Short Label`: 2–5 words, concise verb-first chip label (e.g., `Polish awkward replies`, `Verify frame variety`).
    5. `Full actionable user prompt`: 1–2 specific, ready-to-send sentences written from the **User**'s perspective. Reference concrete filenames, identifiers, metrics, constraints, or findings mentioned in the conversation when applicable.
    6. Make all 3 suggestions meaningfully distinct (for example: fix/refine an issue, verify/audit results, and take a logical next step).
    7. Do not repeat completed requests or ask as the Assistant.

    <content>
    {content}
    </content>
""".trimIndent()
