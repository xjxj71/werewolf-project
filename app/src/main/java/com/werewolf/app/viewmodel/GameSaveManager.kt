package com.werewolf.app.viewmodel

import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.UserConfigEntity
import com.werewolf.engine.GameEngine
import com.werewolf.engine.model.*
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
     * 存档
     */
    fun saveGame(engine: GameEngine, boardSize: Int, personas: Map<String, AIPersona>): Boolean {
        try {
            val state = engine.state ?: return false
            val json = JSONObject().apply {
                put("boardSize", boardSize)
                put("currentRound", state.currentRound)
                put("currentPhase", state.currentPhase.name)
                put("witchSaveUsed", state.isWitchSaveUsed)
                put("witchPoisonUsed", state.isWitchPoisonUsed)
                put("policeChief", state.policeChief ?: JSONObject.NULL)
                put("policeBadgeDestroyed", state.isPoliceBadgeDestroyed)
                put("guardLastTarget", state.guardLastTarget ?: JSONObject.NULL)
                put("wolfKillTarget", state.wolfKillTarget ?: JSONObject.NULL)
                put("witchSaveTarget", state.witchSaveTarget ?: JSONObject.NULL)
                put("witchPoisonTarget", state.witchPoisonTarget ?: JSONObject.NULL)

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
                    })
                }
                put("players", playersArr)
            }

            val config = UserConfigEntity().apply {
                key = "game_save"
                value = json.toString()
            }
            gameDao.saveConfig(config)
            return true
        } catch (e: Exception) {
            return false
        }
    }

    /**
     * 读档
     * @return Pair(boardSize, personas) 或 null
     */
    fun loadGame(engine: GameEngine): Pair<Int, Map<String, AIPersona>>? {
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

                players.add(player)
                if (personaId != null) personaIds[player.playerIndex] = personaId
            }

            // 创建游戏状态
            val config = when (boardSize) {
                6 -> BoardConfig.create6Player()
                9 -> BoardConfig.create9Player()
                10 -> BoardConfig.create10Player()
                12 -> BoardConfig.create12Player(true)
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
            if (!json.isNull("wolfKillTarget")) state.setWolfKillTarget(json.getInt("wolfKillTarget"))
            if (!json.isNull("witchSaveTarget")) state.setWitchSaveTarget(json.getInt("witchSaveTarget"))
            if (!json.isNull("witchPoisonTarget")) state.setWitchPoisonTarget(json.getInt("witchPoisonTarget"))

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
                            pObj.optDouble("suspicion", 0.5).toFloat(),
                            pObj.optDouble("drama", 0.5).toFloat(),
                            pObj.optDouble("logic", 0.5).toFloat(),
                            pObj.optDouble("emotion", 0.5).toFloat()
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

            return Pair(boardSize, personas)
        } catch (e: Exception) {
            return null
        }
    }

    /**
     * 删除存档
     */
    fun deleteSave() {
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
    fun hasSave(): Boolean {
        val save = gameDao.getConfig("game_save")
        return !save.isNullOrEmpty()
    }
}
