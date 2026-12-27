package com.werewolf.app.viewmodel

import com.werewolf.engine.model.VoteRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameSessionSnapshotTest {
    @Test
    fun roundTripPreservesWaitingOperationAndPendingEvents() {
        val vote = VoteRecord().apply {
            voterIndex = 3
            targetIndex = 5
        }
        val snapshot = GameSessionSnapshot(
            waitingOperation = "pk_vote",
            inputPrompt = "请选择PK候选人",
            pendingVoteOutPlayerIndex = 2,
            pendingExplosion = true,
            pendingBadgePlayerIndex = 4,
            pendingAIVotes = listOf(vote),
            pendingElectionAIVotes = mapOf(4 to 6),
            electionCandidateIndices = listOf(2, 5),
            currentDaySpeechOrder = listOf(1, 3, 4),
            lastWordsCursor = 1,
            nightResolved = true,
            policeElectionHeld = true,
            speechOrderStartIndex = 3,
            messages = listOf(ChatMessage("系统", "🗳️", "平票", isSystem = true))
        )

        val restored = GameSessionSnapshot.fromJson(snapshot.toJson())

        assertEquals(2, restored.schemaVersion)
        assertEquals("pk_vote", restored.waitingOperation)
        assertEquals(2, restored.pendingVoteOutPlayerIndex)
        assertEquals(true, restored.pendingExplosion)
        assertEquals(4, restored.pendingBadgePlayerIndex)
        assertEquals(3, restored.pendingAIVotes.single().voterIndex)
        assertEquals(5, restored.pendingAIVotes.single().targetIndex)
        assertEquals(mapOf(4 to 6), restored.pendingElectionAIVotes)
        assertEquals(listOf(2, 5), restored.electionCandidateIndices)
        assertEquals(listOf(1, 3, 4), restored.currentDaySpeechOrder)
        assertEquals(1, restored.lastWordsCursor)
        assertEquals(true, restored.nightResolved)
        assertEquals(true, restored.policeElectionHeld)
        assertEquals(3, restored.speechOrderStartIndex)
        assertEquals("平票", restored.messages.single().content)
    }

    @Test
    fun missingOptionalValuesUseSafeDefaults() {
        val restored = GameSessionSnapshot.fromJson(org.json.JSONObject())

        assertNull(restored.waitingOperation)
        assertNull(restored.pendingVoteOutPlayerIndex)
        assertEquals(emptyList<VoteRecord>(), restored.pendingAIVotes)
        assertEquals(emptyList<ChatMessage>(), restored.messages)
    }
}
