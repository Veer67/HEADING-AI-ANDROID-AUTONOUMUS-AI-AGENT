package heading.ai.ztra.data.repository

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import heading.ai.ztra.data.model.ChatTurn
import heading.ai.ztra.data.preferences.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ChatSession(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val turns: List<ChatTurn>,
    val isFavorite: Boolean = false
)

class ChatRepository(private val preferences: AppPreferences) {

    private val gson = Gson()
    private val _turns = MutableStateFlow<List<ChatTurn>>(emptyList())
    val turns: StateFlow<List<ChatTurn>> = _turns.asStateFlow()

    private val _sessions = MutableStateFlow<List<ChatSession>>(emptyList())
    val sessions: StateFlow<List<ChatSession>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow("default")
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    init {
        val loadedSessions = loadSessionsFromPrefs()
        if (loadedSessions.isNotEmpty()) {
            _sessions.value = loadedSessions
            val desiredId = preferences.activeChatSessionId
            val active = loadedSessions.firstOrNull { it.id == desiredId } ?: loadedSessions.first()
            _activeSessionId.value = active.id
            _turns.value = active.turns
        } else {
            val legacyTurns = preferences.loadChatHistory()
            val initial = ChatSession(
                id = "default",
                title = titleFromTurns(legacyTurns),
                updatedAt = System.currentTimeMillis(),
                turns = legacyTurns
            )
            _sessions.value = listOf(initial)
            _activeSessionId.value = initial.id
            _turns.value = legacyTurns
            persistSessions()
        }
    }

    @Synchronized
    fun addTurn(userText: String, headingText: String) {
        val cleanUser = userText.trim()
        val cleanHeading = headingText.trim()

        if (cleanUser.isEmpty() && cleanHeading.isEmpty()) return

        val currentList = _turns.value.toMutableList()
        if (currentList.isNotEmpty()) {
            val last = currentList.last()
            if (last.userTranscript == cleanUser && last.headingResponse == cleanHeading) {
                return
            }
        }

        val newTurn = ChatTurn(
            userTranscript = cleanUser.ifEmpty { "(Audio query)" },
            headingResponse = cleanHeading.ifEmpty { "(Audio response)" }
        )

        currentList.add(newTurn)
        if (currentList.size > 100) {
            currentList.removeAt(0)
        }

        _turns.value = currentList
        preferences.saveChatHistory(currentList)
        updateActiveSessionTurns(currentList)
    }

    @Synchronized
    fun startNewConversation(): ChatSession {
        val id = "session-${System.currentTimeMillis()}"
        val fresh = ChatSession(
            id = id,
            title = "New Conversation",
            updatedAt = System.currentTimeMillis(),
            turns = emptyList()
        )
        val nonEmptyExisting = _sessions.value.filter { it.turns.isNotEmpty() || it.id == _activeSessionId.value }
        val deduped = (listOf(fresh) + nonEmptyExisting.filterNot { it.id == id && it.turns.isEmpty() }).take(20)
        _sessions.value = deduped
        _activeSessionId.value = id
        _turns.value = emptyList()
        preferences.activeChatSessionId = id
        preferences.saveChatHistory(emptyList())
        persistSessions()
        return fresh
    }

    @Synchronized
    fun switchSession(sessionId: String) {
        val target = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        _activeSessionId.value = target.id
        _turns.value = target.turns
        preferences.activeChatSessionId = target.id
        preferences.saveChatHistory(target.turns)
    }

    @Synchronized
    fun toggleFavoriteSession(sessionId: String) {
        _sessions.value = _sessions.value.map { session ->
            if (session.id == sessionId) session.copy(isFavorite = !session.isFavorite) else session
        }
        persistSessions()
    }

    @Synchronized
    fun deleteTurn(turnId: String) {
        val updated = _turns.value.filterNot { it.id == turnId }
        if (updated.size == _turns.value.size) return
        _turns.value = updated
        preferences.saveChatHistory(updated)
        updateActiveSessionTurns(updated)
    }

    @Synchronized
    fun deleteSession(sessionId: String) {
        val remaining = _sessions.value.filterNot { it.id == sessionId }
        if (remaining.isEmpty()) {
            val fresh = ChatSession(
                id = "default",
                title = "New Conversation",
                updatedAt = System.currentTimeMillis(),
                turns = emptyList()
            )
            _sessions.value = listOf(fresh)
            _activeSessionId.value = fresh.id
            _turns.value = emptyList()
            preferences.activeChatSessionId = fresh.id
            preferences.saveChatHistory(emptyList())
        } else {
            _sessions.value = remaining
            if (_activeSessionId.value == sessionId) {
                val next = remaining.first()
                _activeSessionId.value = next.id
                _turns.value = next.turns
                preferences.activeChatSessionId = next.id
                preferences.saveChatHistory(next.turns)
            }
        }
        persistSessions()
    }

    @Synchronized
    fun clearAllSessions() {
        val fresh = ChatSession(
            id = "default",
            title = "New Conversation",
            updatedAt = System.currentTimeMillis(),
            turns = emptyList()
        )
        _sessions.value = listOf(fresh)
        _activeSessionId.value = fresh.id
        _turns.value = emptyList()
        preferences.activeChatSessionId = fresh.id
        preferences.clearChatHistory()
        persistSessions()
    }

    @Synchronized
    fun clearHistory() {
        _turns.value = emptyList()
        preferences.clearChatHistory()
        updateActiveSessionTurns(emptyList())
    }

    private fun updateActiveSessionTurns(updatedTurns: List<ChatTurn>) {
        val currentId = _activeSessionId.value
        val existingList = _sessions.value.toMutableList()
        val idx = existingList.indexOfFirst { it.id == currentId }
        val existingFav = existingList.getOrNull(idx)?.isFavorite ?: false
        val updated = ChatSession(
            id = currentId,
            title = titleFromTurns(updatedTurns),
            updatedAt = System.currentTimeMillis(),
            turns = updatedTurns,
            isFavorite = existingFav
        )
        if (idx >= 0) {
            existingList[idx] = updated
        } else {
            existingList.add(0, updated)
        }
        _sessions.value = existingList.sortedByDescending { it.updatedAt }.take(20)
        persistSessions()
    }

    private fun titleFromTurns(turns: List<ChatTurn>): String {
        val first = turns.firstOrNull()?.userTranscript?.trim().orEmpty()
        return when {
            first.isBlank() -> "New Conversation"
            first.length <= 36 -> first
            else -> first.take(33) + "..."
        }
    }

    private fun loadSessionsFromPrefs(): List<ChatSession> {
        val json = preferences.loadChatSessionsJson() ?: return emptyList()
        return try {
            val type = object : TypeToken<List<ChatSession>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistSessions() {
        try {
            preferences.saveChatSessionsJson(gson.toJson(_sessions.value))
        } catch (_: Exception) {
        }
    }
}
