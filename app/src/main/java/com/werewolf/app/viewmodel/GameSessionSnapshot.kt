package com.werewolf.app.viewmodel

import com.werewolf.engine.model.VoteRecord
import org.json.JSONArray
import org.json.JSONObject

data class GameSessionSnapshot(
    val schemaVersion: Int = 2,
    val waitingOperation: String? = null,
    val inputPrompt: String = "",
    val pendingVoteOutPlayerIndex: Int? = null,
    val pendingExplosion: Boolean = false,
    val pendingBadgePlayerIndex: Int? = null,
    val pendingAIVotes: List<VoteRecord> = emptyList(),
    val pendingElectionAIVotes: Map<Int, Int> = emptyMap(),
    val electionCandidateIndices: List<Int> = emptyList(),
    val currentDaySpeechOrder: List<Int> = emptyList(),
    val lastWordsCursor: Int = 0,
    val nightResolved: Boolean = false,
    val policeElectionHeld: Boolean = false,
    val speechOrderStartIndex: Int? = null,
    val messages: List<ChatMessage> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("waitingOperation", waitingOperation ?: JSONObject.NULL)
        put("inputPrompt", inputPrompt)
        put("pendingVoteOutPlayerIndex", pendingVoteOutPlayerIndex ?: JSONObject.NULL)
        put("pendingExplosion", pendingExplosion)
        put("pendingBadgePlayerIndex", pendingBadgePlayerIndex ?: JSONObject.NULL)
        put("lastWordsCursor", lastWordsCursor)
        put("nightResolved", nightResolved)
        put("policeElectionHeld", policeElectionHeld)
        put("speechOrderStartIndex", speechOrderStartIndex ?: JSONObject.NULL)
        put("pendingAIVotes", JSONArray().apply {
            pendingAIVotes.forEach { vote ->
                put(JSONObject().apply {
                    put("voter", vote.voterIndex)
                    put("target", vote.targetIndex ?: JSONObject.NULL)
                })
            }
        })
        put("pendingElectionAIVotes", JSONObject().apply {
            pendingElectionAIVotes.forEach { (voter, target) -> put(voter.toString(), target) }
        })
        put("electionCandidateIndices", JSONArray().apply { electionCandidateIndices.forEach { put(it) } })
        put("currentDaySpeechOrder", JSONArray().apply { currentDaySpeechOrder.forEach { put(it) } })
        put("messages", JSONArray().apply {
            messages.forEach { message ->
                put(JSONObject().apply {
                    put("sender", message.sender)
                    put("emoji", message.emoji)
                    put("content", message.content)
                    put("isSystem", message.isSystem)
                    put("isMe", message.isMe)
                    put("timestamp", message.timestamp)
                    put("durationMs", message.durationMs ?: JSONObject.NULL)
                })
            }
        })
    }

    companion object {
        fun fromJson(json: JSONObject): GameSessionSnapshot {
            val votes = mutableListOf<VoteRecord>()
            val votesJson = json.optJSONArray("pendingAIVotes") ?: JSONArray()
            for (index in 0 until votesJson.length()) {
                val item = votesJson.getJSONObject(index)
                votes.add(VoteRecord().apply {
                    voterIndex = item.getInt("voter")
                    if (!item.isNull("target")) targetIndex = item.getInt("target")
                })
            }
            val electionVotes = mutableMapOf<Int, Int>()
            val electionJson = json.optJSONObject("pendingElectionAIVotes") ?: JSONObject()
            electionJson.keys().forEach { key -> electionVotes[key.toInt()] = electionJson.getInt(key) }

            return GameSessionSnapshot(
                schemaVersion = json.optInt("schemaVersion", 1),
                waitingOperation = json.optString("waitingOperation").takeUnless { it.isBlank() || it == "null" },
                inputPrompt = json.optString("inputPrompt"),
                pendingVoteOutPlayerIndex = json.optInt("pendingVoteOutPlayerIndex").takeIf { it > 0 },
                pendingExplosion = json.optBoolean("pendingExplosion"),
                pendingBadgePlayerIndex = json.optInt("pendingBadgePlayerIndex").takeIf { it > 0 },
                pendingAIVotes = votes,
                pendingElectionAIVotes = electionVotes,
                electionCandidateIndices = json.optJSONArray("electionCandidateIndices").toIntList(),
                currentDaySpeechOrder = json.optJSONArray("currentDaySpeechOrder").toIntList(),
                lastWordsCursor = json.optInt("lastWordsCursor"),
                nightResolved = json.optBoolean("nightResolved"),
                policeElectionHeld = json.optBoolean("policeElectionHeld"),
                speechOrderStartIndex = json.optInt("speechOrderStartIndex").takeIf { it > 0 },
                messages = readMessages(json.optJSONArray("messages") ?: JSONArray())
            )
        }

        private fun readMessages(json: JSONArray): List<ChatMessage> {
            val messages = mutableListOf<ChatMessage>()
            for (index in 0 until json.length()) {
                val item = json.getJSONObject(index)
                messages.add(ChatMessage(
                    sender = item.getString("sender"),
                    emoji = item.getString("emoji"),
                    content = item.getString("content"),
                    isSystem = item.optBoolean("isSystem"),
                    isMe = item.optBoolean("isMe"),
                    timestamp = item.optLong("timestamp", System.currentTimeMillis()),
                    durationMs = item.optLong("durationMs").takeIf { it > 0 }
                ))
            }
            return messages
        }

        private fun JSONArray?.toIntList(): List<Int> {
            if (this == null) return emptyList()
            return (0 until length()).map { getInt(it) }
        }
    }
}
