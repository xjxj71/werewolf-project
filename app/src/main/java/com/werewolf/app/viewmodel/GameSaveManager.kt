package com.werewolf.app.viewmodel

import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.UserConfigEntity
import com.werewolf.engine.GameEngine
import com.werewolf.engine.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 游戏存档管理
 * 将当前游戏状态序列化为 JSON 存入 Room
 */
@Singleton
class GameSaveManager @Inject constructor(
    private val gameDao: GameDao
) {
    /**
     * 存档（Room 阻塞访问，统一放 IO 线程）
     */
    suspend fun saveGame(
        engine: GameEngine,
        boardSize: Int,
        personas: Map<String, AIPersona>,
        snapshot: GameSessionSnapshot = GameSessionSnapshot()
    ): Boolean = withContext(Dispatchers.IO) { saveGameSync(engine, boardSize, personas, snapshot) }

    private fun saveGameSync(
        engine: GameEngine,
        boardSize: Int,
        personas: Map<String, AIPersona>,
        snapshot: GameSessionSnapshot
    ): Boolean {
        try {
            val state = engine.state ?: return false
            val json = JSONObject().apply {
                put("boardSize", boardSize)
                put("hasGuard", state.players.any { it.role == Role.GUARD })
                put("currentRound", state.currentRound)
                put("currentPhase", state.currentPhase.name)
                put("witchSaveUsed", state.isWitchSaveUsed)
                put("witchPoisonUsed", state.isWitchPoisonUsed)
                put("policeChief", state.policeChief ?: JSONObject.NULL)
                put("policeBadgeDestroyed", state.isPoliceBadgeDestroyed)
                put("guardLastTarget", state.guardLastTarget ?: JSONObject.NULL)
                put("guardCurrentTarget", state.guardCurrentTarget ?: JSONObject.NULL)
                put("pkTied", state.isPkTied)
                put("wolfKillTarget", state.wolfKillTarget ?: JSONObject.NULL)
                put("witchSaveTarget", state.witchSaveTarget ?: JSONObject.NULL)
                put("witchPoisonTarget", state.witchPoisonTarget ?: JSONObject.NULL)
                put("pkCandidates", state.pkCandidates?.let { arr ->
                    JSONArray().apply { arr.forEach { put(it) } }
                } ?: JSONObject.NULL)
                put("wolfExploded", state.isWolfExploded)
                put("explodedWolfIndex", state.explodedWolfIndex ?: JSONObject.NULL)
                put("lastWordsAfterVote", state.isLastWordsAfterVote)
                put("lastWordsPlayerIndex", state.lastWordsPlayerIndex ?: JSONObject.NULL)
                put("witchSaveAvailableRound1", state.isWitchSaveAvailableRound1)
                put("winner", state.winner ?: JSONObject.NULL)
                put("startedAt", state.startedAt)
                put("finishedAt", state.finishedAt)
                put("session", snapshot.toJson())
                put("seerChecks", JSONArray().apply {
                    state.seerChecks.forEach { c ->
                        put(JSONObject().apply {
                            put("round", c.round)
                            put("targetIndex", c.targetIndex)
                            put("camp", c.camp)
                        })
                    }
                })

                val playersArr = JSONArray()
                for (p in state.players) {
                    playersArr.put(JSONObject().apply {
                        put("index", p.playerIndex)
                        put("isHuman", p.isHuman)
                        put("role", p.role.name)
                        put("camp", p.camp)
                        put("isAlive", p.isAlive)
                        put("personaId", p.personaId ?: JSONObject.NULL)
                        put("diedRound", p.diedRound ?: JSONObject.NULL)
                        put("diedReason", p.diedReason ?: JSONObject.NULL)
                        put("isPolice", p.isPolice)
                        put("hasPoliceBadge", p.isHasPoliceBadge)
                        put("wolfKingTookSomeone", p.isWolfKingTookSomeone)
                        put("idiotRevealed", p.isIdiotRevealed)
                        put("hunterShot", p.isHunterShot)
                    })
                }
                put("players", playersArr)
            }

            val config = UserConfigEntity().apply {
                key = "game_save"
                value = json.toString()
            }
            gameDao.saveConfig(config)

            // 持久化本局用到的 AI 人设（读档时按 persona_<id> 重建）
            for (persona in personas.values) {
                try {
                    val pJson = JSONObject().apply {
                        put("name", persona.name)
                        put("emoji", persona.emoji)
                        persona.voiceId?.let { put("voiceId", it) }
                        persona.personality?.let { p ->
                            put("trait", p.trait ?: "")
                            put("speechStyle", p.speechStyle ?: "")
                            put("suspicionSensitivity", p.suspicionSensitivity.toDouble())
                            put("bluffTendency", p.bluffTendency.toDouble())
                            put("allianceEagerness", p.allianceEagerness.toDouble())
                            put("emotionalReactivity", p.emotionalReactivity.toDouble())
                        }
                    }
                    gameDao.saveConfig(UserConfigEntity().apply {
                        key = "persona_${persona.id}"
                        value = pJson.toString()
                    })
                } catch (_: Exception) {
                    // 单个人设保存失败不影响整体存档
                }
            }
            return true
        } catch (e: Exception) {
            return false
        }
    }

    /**
     * 读档
     * @return Pair(boardSize, personas) 或 null
     */
    suspend fun loadGame(engine: GameEngine): Triple<Int, Map<String, AIPersona>, GameSessionSnapshot>? =
        withContext(Dispatchers.IO) { loadGameSync(engine) }

    private fun loadGameSync(engine: GameEngine): Triple<Int, Map<String, AIPersona>, GameSessionSnapshot>? {
        try {
            val jsonStr = gameDao.getConfig("game_save") ?: return null
            val json = JSONObject(jsonStr)
            val boardSize = json.getInt("boardSize")

            // 恢复玩家
            val playersArr = json.getJSONArray("players")
            val players = mutableListOf<Player>()
            val personaIds = mutableMapOf<Int, String>()

            for (i in 0 until playersArr.length()) {
                val pObj = playersArr.getJSONObject(i)
                val role = Role.valueOf(pObj.getString("role"))
                val isHuman = pObj.getBoolean("isHuman")
                val personaId = if (pObj.isNull("personaId")) null else pObj.getString("personaId")

                val player = Player(
                    pObj.getInt("index"),
                    isHuman,
                    role,
                    personaId
                )
                player.isAlive = pObj.getBoolean("isAlive")
                player.camp = pObj.getString("camp")
                player.isPolice = pObj.getBoolean("isPolice")
                if (!pObj.isNull("diedRound")) player.diedRound = pObj.getInt("diedRound")
                if (!pObj.isNull("diedReason")) player.diedReason = pObj.getString("diedReason")
                player.setHasPoliceBadge(pObj.optBoolean("hasPoliceBadge", false))
                player.setWolfKingTookSomeone(pObj.optBoolean("wolfKingTookSomeone", false))
                player.setIdiotRevealed(pObj.optBoolean("idiotRevealed", false))
                player.setHunterShot(pObj.optBoolean("hunterShot", false))

                players.add(player)
                if (personaId != null) personaIds[player.playerIndex] = personaId
            }

            // 创建游戏状态
            val hasGuard = if (json.has("hasGuard")) json.getBoolean("hasGuard") else true
            val config = when (boardSize) {
                6 -> BoardConfig.create6Player()
                9 -> BoardConfig.create9Player()
                10 -> BoardConfig.create10Player()
                12 -> BoardConfig.create12Player(hasGuard)
                else -> BoardConfig.create6Player()
            }

            // 通过 newGame 创建基础状态，然后覆盖
            engine.newGame(config, 1, null)

            // 恢复状态
            val state = engine.state
            state.setPlayers(players)
            state.setCurrentRound(json.getInt("currentRound"))
            state.setCurrentPhase(GameState.Phase.valueOf(json.getString("currentPhase")))
            state.setWitchSaveUsed(json.getBoolean("witchSaveUsed"))
            state.setWitchPoisonUsed(json.getBoolean("witchPoisonUsed"))
            if (!json.isNull("policeChief")) state.setPoliceChief(json.getInt("policeChief"))
            state.setPoliceBadgeDestroyed(json.getBoolean("policeBadgeDestroyed"))
            if (!json.isNull("guardLastTarget")) state.setGuardLastTarget(json.getInt("guardLastTarget"))
            if (!json.isNull("guardCurrentTarget")) state.setGuardCurrentTarget(json.getInt("guardCurrentTarget"))
            state.setPkTied(json.optBoolean("pkTied", false))
            if (!json.isNull("wolfKillTarget")) state.setWolfKillTarget(json.getInt("wolfKillTarget"))
            if (!json.isNull("witchSaveTarget")) state.setWitchSaveTarget(json.getInt("witchSaveTarget"))
            if (!json.isNull("witchPoisonTarget")) state.setWitchPoisonTarget(json.getInt("witchPoisonTarget"))
            if (!json.isNull("pkCandidates")) {
                val arr = json.getJSONArray("pkCandidates")
                state.setPkCandidates((0 until arr.length()).map { arr.getInt(it) })
            }
            if (json.has("wolfExploded")) state.setWolfExploded(json.getBoolean("wolfExploded"))
            if (!json.isNull("explodedWolfIndex")) state.setExplodedWolfIndex(json.getInt("explodedWolfIndex"))
            if (json.has("lastWordsAfterVote")) state.setLastWordsAfterVote(json.getBoolean("lastWordsAfterVote"))
            if (!json.isNull("lastWordsPlayerIndex")) state.setLastWordsPlayerIndex(json.getInt("lastWordsPlayerIndex"))
            if (json.has("witchSaveAvailableRound1")) state.setWitchSaveAvailableRound1(json.getBoolean("witchSaveAvailableRound1"))
            if (!json.isNull("winner")) state.setWinner(json.getString("winner"))
            if (json.has("startedAt")) state.setStartedAt(json.getLong("startedAt"))
            if (json.has("finishedAt")) state.setFinishedAt(json.getLong("finishedAt"))
            if (json.has("seerChecks")) {
                val checksArr = json.getJSONArray("seerChecks")
                val checks = mutableListOf<SeerCheck>()
                for (i in 0 until checksArr.length()) {
                    val c = checksArr.getJSONObject(i)
                    checks.add(SeerCheck(c.getInt("round"), c.getInt("targetIndex"), c.getString("camp")))
                }
                state.setSeerChecks(checks)
            }

            // 重建人设映射：从 Room 读取已保存的人设数据
            val personas = mutableMapOf<String, AIPersona>()
            for ((_, pId) in personaIds) {
                val personaJson = gameDao.getConfig("persona_$pId")
                if (personaJson != null) {
                    try {
                        val pObj = JSONObject(personaJson)
                        val personality = AIPersona.Personality(
                            pObj.optString("trait", ""),
                            pObj.optString("speechStyle", ""),
                            pObj.optDouble("suspicionSensitivity", 0.5).toFloat(),
                            pObj.optDouble("bluffTendency", 0.5).toFloat(),
                            pObj.optDouble("allianceEagerness", 0.5).toFloat(),
                            pObj.optDouble("emotionalReactivity", 0.5).toFloat()
                        )
                        val persona = AIPersona()
                        persona.id = pId
                        persona.name = pObj.optString("name", pId)
                        persona.emoji = pObj.optString("emoji", "?")
                        persona.personality = personality
                        if (!pObj.isNull("voiceId")) {
                            persona.voiceId = pObj.getString("voiceId")
                        }
                        personas[pId] = persona
                    } catch (_: Exception) {
                        // 单个人设解析失败不影响整体
                    }
                }
            }

            val snapshot = json.optJSONObject("session")?.let { GameSessionSnapshot.fromJson(it) }
                ?: GameSessionSnapshot(schemaVersion = 1)
            return Triple(boardSize, personas, snapshot)
        } catch (e: Exception) {
            return null
        }
    }

    /**
     * 删除存档
     */
    suspend fun deleteSave() = withContext(Dispatchers.IO) { deleteSaveSync() }

    private fun deleteSaveSync() {
        try {
            val config = UserConfigEntity().apply {
                key = "game_save"
                value = ""
            }
            gameDao.saveConfig(config)
        } catch (_: Exception) {}
    }

    /**
     * 是否有存档
     */
    suspend fun hasSave(): Boolean = withContext(Dispatchers.IO) {
        val save = gameDao.getConfig("game_save")
        !save.isNullOrEmpty()
    }
}
