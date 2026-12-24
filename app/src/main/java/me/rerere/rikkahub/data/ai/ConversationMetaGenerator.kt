package me.rerere.rikkahub.data.ai

import android.content.Context
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.model.ChatSuggestion
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.getChatModelOf
import me.rerere.rikkahub.utils.applyPlaceholders
import java.util.Locale

/** 用快速模型生成会话的标题和聊天建议，只负责请求模型，写回会话由调用方处理 */
class ConversationMetaGenerator(
    private val context: Context,
    private val providerManager: ProviderManager,
    private val usageRecorder: UsageRecorder,
) {
    /** 快速模型或它的提供商找不到时抛出异常，提示用户检查设置 */
    suspend fun generateTitle(settings: Settings, conversation: Conversation): String {
        val model = settings.findModelById(settings.fastModelId)
            ?: throw IllegalStateException(context.getString(R.string.error_fast_model_not_found))
        val provider = model.findProvider(settings.providers)
            ?: throw IllegalStateException(context.getString(R.string.error_fast_model_provider_not_found))
        return generate(
            model = model,
            provider = provider,
            reasoningLevel = settings.fastModelReasoningLevel,
            conversation = conversation,
            prompt = settings.titlePrompt,
            recentMessages = 4,
            maxMessageLength = 500,
            source = UsageSource.TITLE,
        ).trim()
    }

    /** 优先使用快速模型；快速模型未配置或不可用时回退到当前会话的聊天模型 */
    suspend fun generateSuggestions(settings: Settings, conversation: Conversation): List<String>? {
        val (model, provider, reasoningLevel) = resolveSuggestionTarget(settings, conversation)
            ?: return null
        val raw = generate(
            model = model,
            provider = provider,
            reasoningLevel = reasoningLevel,
            conversation = conversation,
            prompt = settings.suggestionPrompt,
            recentMessages = 8,
            maxMessageLength = 1200,
            source = UsageSource.SUGGESTION,
        )
        return ChatSuggestion.parseModelOutput(raw)
            .map { it.encode() }
    }

    private data class GenerationTarget(
        val model: Model,
        val provider: ProviderSetting,
        val reasoningLevel: ReasoningLevel,
    )

    private fun resolveSuggestionTarget(
        settings: Settings,
        conversation: Conversation,
    ): GenerationTarget? {
        val fastModel = settings.findModelById(settings.fastModelId)
        val fastProvider = fastModel?.findProvider(settings.providers)
        if (fastModel != null && fastProvider != null) {
            return GenerationTarget(
                model = fastModel,
                provider = fastProvider,
                reasoningLevel = settings.fastModelReasoningLevel,
            )
        }
        val chatModel = settings.getChatModelOf(conversation)
        val chatProvider = chatModel?.findProvider(settings.providers)
        if (chatModel != null && chatProvider != null) {
            return GenerationTarget(
                model = chatModel,
                provider = chatProvider,
                reasoningLevel = ReasoningLevel.AUTO,
            )
        }
        return null
    }

    private suspend fun generate(
        model: Model,
        provider: ProviderSetting,
        reasoningLevel: ReasoningLevel,
        conversation: Conversation,
        prompt: String,
        recentMessages: Int,
        maxMessageLength: Int,
        source: UsageSource,
    ): String {
        val result = usageRecorder.wrap(
            providerManager.getProviderByType(provider),
            UsageTag(source, conversation.assistantId, conversation.id),
        ).generateText(
            providerSetting = provider,
            messages = listOf(
                UIMessage.user(
                    prompt.applyPlaceholders(
                        "locale" to Locale.getDefault().displayName,
                        "content" to conversation.currentMessages
                            .takeLast(recentMessages)
                            .joinToString("\n\n") { it.summaryAsText(maxLength = maxMessageLength) },
                    )
                ),
            ),
            params = backgroundTextGenerationParams(model, conversation.id, reasoningLevel),
        )
        return result.message.toText()
    }
}
