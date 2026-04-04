package com.werewolf.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.werewolf.ai.AIDecisionEngine
import com.werewolf.engine.GameEngine
import com.werewolf.engine.model.AIPersona
import com.werewolf.engine.model.Role
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * 狼人夜间私聊 ViewModel
 */
@HiltViewModel
class WolfChatViewModel @Inject constructor(
    private val engine: GameEngine,
    private val aiEngine: AIDecisionEngine
) : ViewModel() {

    private val _messages = MutableStateFlow<List<WolfChatMessage>>(emptyList())
    val messages: StateFlow<List<WolfChatMessage>> = _messages

    private val chatMessages = mutableListOf<WolfChatMessage>()
    private var personas: Map<String, AIPersona> = emptyMap()

    fun setPersonas(p: Map<String, AIPersona>) {
        personas = p
    }

    /**
     * AI 狼人之间讨论选择刀杀目标
     */
    fun startWolfDiscussion() {
        viewModelScope.launch {
            chatMessages.clear()
            val wolves = engine.state.aliveWolves

            addMessage("system", "🐺", "狼人请讨论今晚刀谁...")

            for (wolf in wolves) {
                if (wolf.isHuman) continue
                val persona = personas[wolf.personaId] ?: continue
                try {
                    val result = withContext(Dispatchers.IO) {
                        aiEngine.generateSpeech(persona, wolf, engine.state,
                            chatMessages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                            "你是狼人，正在和狼队友讨论今晚刀谁")
                    }
                    addMessage(persona.name, persona.emoji, result.content)
                } catch (e: Exception) {
                    addMessage(persona.name, persona.emoji, "嗯...我再想想...")
                }
            }
        }
    }

    fun humanWolfSays(content: String) {
        addMessage("你", "🐺", content, isMe = true)
    }

    private fun addMessage(sender: String, emoji: String, content: String, isMe: Boolean = false) {
        chatMessages.add(WolfChatMessage(sender, emoji, content, isMe))
        _messages.value = chatMessages.toList()
    }
}

data class WolfChatMessage(
    val sender: String,
    val emoji: String,
    val content: String,
    val isMe: Boolean = false
)
