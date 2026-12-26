package com.werewolf.app.ui

import com.werewolf.engine.model.AIPersona
import org.json.JSONArray
import org.json.JSONObject

/**
 * AI 人设的本地持久化（SharedPreferences）与默认人设表。
 * 从旧 PersonaEditorScreen.kt 抽出，供 GameViewModel / 人设编辑页共用。
 */

val defaultPersonas = listOf(
    AIPersona("xiaohu", "小狐狸", "🦊", AIPersona.Personality("狡猾机敏", "拐弯抹角", 0.8f, 0.9f, 0.3f, 0.5f), "female_young_energetic"),
    AIPersona("laoshi", "老实人", "🐻", AIPersona.Personality("憨厚直率", "有话直说", 0.3f, 0.1f, 0.7f, 0.4f), "male_calm"),
    AIPersona("xiaobaitu", "小白兔", "🐰", AIPersona.Personality("胆小善良", "结结巴巴", 0.9f, 0.2f, 0.6f, 0.8f), "female_young_shy"),
    AIPersona("fenxishi", "分析师", "🦉", AIPersona.Personality("冷静理性", "逻辑严密", 0.7f, 0.3f, 0.4f, 0.2f), "male_mature"),
    AIPersona("fuchouzhe", "复仇者", "🦅", AIPersona.Personality("记仇执着", "犀利直接", 0.9f, 0.5f, 0.3f, 0.9f), "male_intense"),
    AIPersona("chenmo", "沉默者", "🐢", AIPersona.Personality("沉默寡言", "言简意赅", 0.5f, 0.4f, 0.2f, 0.1f), "male_calm"),
    AIPersona("dushe", "毒舌", "🐍", AIPersona.Personality("刻薄毒辣", "冷嘲热讽", 0.7f, 0.6f, 0.3f, 0.7f), "female_mature"),
    AIPersona("heshilao", "和事佬", "🐼", AIPersona.Personality("温和圆滑", "和气生财", 0.3f, 0.2f, 0.9f, 0.3f), "male_warm"),
    AIPersona("xijing", "戏精", "🎭", AIPersona.Personality("戏剧夸张", "情感丰富", 0.4f, 0.8f, 0.5f, 1.0f), "female_dramatic"),
    AIPersona("laohaoren", "老好人", "🐕", AIPersona.Personality("善良轻信", "真诚友善", 0.2f, 0.1f, 0.8f, 0.5f), "male_kind"),
    AIPersona("huaiyilun", "怀疑论", "🐱", AIPersona.Personality("多疑敏感", "步步紧逼", 1.0f, 0.4f, 0.3f, 0.6f), "female_suspicious"),
    AIPersona("fumoasi", "福尔摩斯", "🔍", AIPersona.Personality("洞察敏锐", "抽丝剥茧", 0.8f, 0.3f, 0.5f, 0.3f), "male_detective")
)

/** 从 SharedPreferences 加载自定义人设 */
fun loadPersonasFromPrefs(context: android.content.Context): List<AIPersona> {
    val prefs = context.getSharedPreferences("personas", android.content.Context.MODE_PRIVATE)
    val json = prefs.getString("persona_data", null) ?: return defaultPersonas
    return try {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            val p = obj.getJSONObject("personality")
            AIPersona(
                obj.getString("id"), obj.getString("name"), obj.getString("emoji"),
                AIPersona.Personality(
                    p.getString("trait"), p.getString("speechStyle"),
                    p.getDouble("suspicionSensitivity").toFloat(),
                    p.getDouble("bluffTendency").toFloat(),
                    p.getDouble("allianceEagerness").toFloat(),
                    p.getDouble("emotionalReactivity").toFloat()
                ),
                if (obj.has("voiceId")) obj.getString("voiceId") else null
            )
        }
    } catch (_: Exception) { defaultPersonas }
}

/** 保存人设到 SharedPreferences */
fun savePersonasToPrefs(context: android.content.Context, personas: List<AIPersona>) {
    val arr = JSONArray()
    personas.forEach { p ->
        arr.put(JSONObject().apply {
            put("id", p.id); put("name", p.name); put("emoji", p.emoji)
            put("voiceId", p.voiceId ?: JSONObject.NULL)
            put("personality", JSONObject().apply {
                put("trait", p.personality.trait); put("speechStyle", p.personality.speechStyle)
                put("suspicionSensitivity", p.personality.suspicionSensitivity)
                put("bluffTendency", p.personality.bluffTendency)
                put("allianceEagerness", p.personality.allianceEagerness)
                put("emotionalReactivity", p.personality.emotionalReactivity)
            })
        })
    }
    context.getSharedPreferences("personas", android.content.Context.MODE_PRIVATE)
        .edit().putString("persona_data", arr.toString()).apply()
}

/** 人设编辑用的可变结构 */
data class EditablePersona(
    val id: String, val name: String, val emoji: String,
    val trait: String, val speechStyle: String,
    val suspicionSensitivity: Float, val bluffTendency: Float,
    val allianceEagerness: Float, val emotionalReactivity: Float,
    val voiceId: String?
)

fun AIPersona.toEditable() = EditablePersona(
    id, name, emoji, personality.trait, personality.speechStyle,
    personality.suspicionSensitivity, personality.bluffTendency,
    personality.allianceEagerness, personality.emotionalReactivity, voiceId
)

fun EditablePersona.toAIPersona() = AIPersona(
    id, name, emoji,
    AIPersona.Personality(trait, speechStyle, suspicionSensitivity, bluffTendency, allianceEagerness, emotionalReactivity),
    voiceId
)
