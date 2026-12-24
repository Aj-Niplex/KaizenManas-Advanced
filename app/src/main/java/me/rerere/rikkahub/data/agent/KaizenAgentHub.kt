package me.rerere.rikkahub.data.agent

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import me.rerere.rikkahub.utils.JsonInstant
import java.io.File
import kotlin.uuid.Uuid

@Serializable
data class AgentGroup(
    val id: String = Uuid.random().toString(),
    val name: String,
    val description: String = "",
    val memberAgentIds: List<String> = emptyList(),
    val isPinned: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
data class AgentActivityEvent(
    val id: String = Uuid.random().toString(),
    val conversationId: String,
    val fromAgentId: String,
    val fromAgentName: String,
    val toAgentId: String,
    val toAgentName: String,
    val summary: String,
    val transcript: String,
    val hopDepth: Int = 1,
    val timestampMillis: Long = System.currentTimeMillis(),
)

@Serializable
data class AgentTodoItem(
    val id: String = Uuid.random().toString(),
    val title: String,
    val ownerAgentName: String = "",
    val completed: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
data class ScheduledAgentTask(
    val id: String = Uuid.random().toString(),
    val title: String,
    val targetUsername: String,
    val instruction: String,
    val scheduleSpec: String, // e.g. "daily 09:00", "every 2h", "2026-12-25 10:00"
    val enabled: Boolean = true,
    val createdByPa: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastRunAtMillis: Long? = null,
)

@Serializable
private data class KaizenHubSnapshot(
    val groups: List<AgentGroup> = emptyList(),
    val activities: List<AgentActivityEvent> = emptyList(),
    val todos: List<AgentTodoItem> = emptyList(),
    val scheduledTasks: List<ScheduledAgentTask> = emptyList(),
    val conversationGroups: Map<String, String> = emptyMap(),
)

/**
 * Local-first multi-agent hub storing Group Chats, Conversation->Group bindings,
 * Agent-to-Agent DM activity transcripts ("Chatted with N agents >"),
 * PA scheduled agent delegations, and structured agent todos.
 */
class KaizenAgentHub(
    private val context: Context,
) {
    private val lock = Any()
    private val storeFile: File by lazy {
        File(File(context.filesDir, "kaizen_hub").apply { mkdirs() }, "hub_state.json")
    }

    private val _groups = MutableStateFlow<List<AgentGroup>>(emptyList())
    val groups: StateFlow<List<AgentGroup>> = _groups.asStateFlow()

    private val _activities = MutableStateFlow<List<AgentActivityEvent>>(emptyList())
    val activities: StateFlow<List<AgentActivityEvent>> = _activities.asStateFlow()

    private val _todos = MutableStateFlow<List<AgentTodoItem>>(emptyList())
    val todos: StateFlow<List<AgentTodoItem>> = _todos.asStateFlow()

    private val _scheduledTasks = MutableStateFlow<List<ScheduledAgentTask>>(emptyList())
    val scheduledTasks: StateFlow<List<ScheduledAgentTask>> = _scheduledTasks.asStateFlow()

    private val _conversationGroups = MutableStateFlow<Map<String, String>>(emptyMap())
    val conversationGroups: StateFlow<Map<String, String>> = _conversationGroups.asStateFlow()

    init {
        loadFromDisk()
    }

    fun createGroup(name: String, memberAgentIds: List<String>, description: String = "", isPinned: Boolean = false): AgentGroup {
        val group = AgentGroup(
            name = name.trim().ifBlank { "Agent Group" },
            description = description.trim(),
            memberAgentIds = memberAgentIds.distinct(),
            isPinned = isPinned,
        )
        synchronized(lock) {
            _groups.value = listOf(group) + _groups.value
            persistLocked()
        }
        return group
    }

    fun bindConversationToGroup(conversationId: String, groupId: String) {
        if (conversationId.isBlank() || groupId.isBlank()) return
        synchronized(lock) {
            _conversationGroups.value = _conversationGroups.value + (conversationId to groupId)
            persistLocked()
        }
    }

    fun groupForConversation(conversationId: String): AgentGroup? {
        val groupId = _conversationGroups.value[conversationId] ?: return null
        return _groups.value.firstOrNull { it.id == groupId }
    }

    fun conversationIdForGroup(groupId: String): String? =
        _conversationGroups.value.entries.firstOrNull { it.value == groupId }?.key

    fun togglePinGroup(groupId: String) {
        synchronized(lock) {
            _groups.value = _groups.value.map {
                if (it.id == groupId) it.copy(isPinned = !it.isPinned) else it
            }
            persistLocked()
        }
    }

    fun deleteGroup(groupId: String) {
        synchronized(lock) {
            _groups.value = _groups.value.filterNot { it.id == groupId }
            _conversationGroups.value = _conversationGroups.value.filterValues { it != groupId }
            persistLocked()
        }
    }

    fun addScheduledTask(
        title: String,
        targetUsername: String,
        instruction: String,
        scheduleSpec: String,
        createdByPa: Boolean = true,
    ): ScheduledAgentTask {
        val task = ScheduledAgentTask(
            title = title.trim().ifBlank { "Scheduled Delegation" },
            targetUsername = targetUsername.trim().removePrefix("@").lowercase(),
            instruction = instruction.trim(),
            scheduleSpec = scheduleSpec.trim().ifBlank { "daily 09:00" },
            createdByPa = createdByPa,
        )
        synchronized(lock) {
            _scheduledTasks.value = listOf(task) + _scheduledTasks.value
            persistLocked()
        }
        return task
    }

    fun toggleScheduledTask(id: String): Boolean {
        var found = false
        synchronized(lock) {
            _scheduledTasks.value = _scheduledTasks.value.map {
                if (it.id == id) {
                    found = true
                    it.copy(enabled = !it.enabled)
                } else it
            }
            if (found) persistLocked()
        }
        return found
    }

    fun deleteScheduledTask(id: String): Boolean {
        var removed = false
        synchronized(lock) {
            val next = _scheduledTasks.value.filterNot { it.id == id }
            removed = next.size != _scheduledTasks.value.size
            if (removed) {
                _scheduledTasks.value = next
                persistLocked()
            }
        }
        return removed
    }

    fun recordAgentActivity(
        conversationId: String,
        fromAgentId: String,
        fromAgentName: String,
        toAgentId: String,
        toAgentName: String,
        summary: String,
        transcript: String,
        hopDepth: Int = 1,
    ): AgentActivityEvent {
        val event = AgentActivityEvent(
            conversationId = conversationId,
            fromAgentId = fromAgentId,
            fromAgentName = fromAgentName,
            toAgentId = toAgentId,
            toAgentName = toAgentName,
            summary = summary.trim().take(240),
            transcript = transcript.trim().take(4000),
            hopDepth = hopDepth,
        )
        synchronized(lock) {
            _activities.value = (listOf(event) + _activities.value).take(300)
            persistLocked()
        }
        return event
    }

    fun activitiesForConversation(conversationId: String): List<AgentActivityEvent> =
        _activities.value.filter { it.conversationId == conversationId }

    fun addTodo(title: String, ownerAgentName: String = ""): AgentTodoItem {
        val item = AgentTodoItem(title = title.trim(), ownerAgentName = ownerAgentName.trim())
        synchronized(lock) {
            _todos.value = listOf(item) + _todos.value
            persistLocked()
        }
        return item
    }

    fun setTodoCompleted(id: String, completed: Boolean): Boolean {
        var found = false
        synchronized(lock) {
            _todos.value = _todos.value.map {
                if (it.id == id) {
                    found = true
                    it.copy(completed = completed)
                } else {
                    it
                }
            }
            if (found) persistLocked()
        }
        return found
    }

    fun deleteTodo(id: String): Boolean {
        var removed = false
        synchronized(lock) {
            val next = _todos.value.filterNot { it.id == id }
            removed = next.size != _todos.value.size
            if (removed) {
                _todos.value = next
                persistLocked()
            }
        }
        return removed
    }

    private fun loadFromDisk() {
        runCatching {
            if (!storeFile.exists()) return
            val snapshot = JsonInstant.decodeFromString<KaizenHubSnapshot>(storeFile.readText())
            _groups.value = snapshot.groups
            _activities.value = snapshot.activities
            _todos.value = snapshot.todos
            _scheduledTasks.value = snapshot.scheduledTasks
            _conversationGroups.value = snapshot.conversationGroups
        }
    }

    private fun persistLocked() {
        runCatching {
            val snapshot = KaizenHubSnapshot(
                groups = _groups.value,
                activities = _activities.value,
                todos = _todos.value,
                scheduledTasks = _scheduledTasks.value,
                conversationGroups = _conversationGroups.value,
            )
            storeFile.writeText(JsonInstant.encodeToString(snapshot))
        }
    }
}
