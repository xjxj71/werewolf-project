package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.werewolf.engine.model.AIPersona

/**
 * 默认人设列表（与 GameViewModel 中的一致）
 */
private val defaultPersonas = listOf(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonaEditorScreen(navController: NavController) {
    var personas by remember { mutableStateOf(defaultPersonas.map { it.toEditable() }) }
    var editingIndex by remember { mutableStateOf(-1) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🎭 AI 人设编辑") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    TextButton(onClick = {
                        // 重置所有
                        personas = defaultPersonas.map { it.toEditable() }
                    }) { Text("重置") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(personas.size) { index ->
                val p = personas[index]
                Card(
                    onClick = { editingIndex = if (editingIndex == index) -1 else index }
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${p.emoji} ${p.name}", style = MaterialTheme.typography.titleMedium)
                        Text("性格：${p.trait}", style = MaterialTheme.typography.bodySmall)
                        Text("风格：${p.speechStyle}", style = MaterialTheme.typography.bodySmall)

                        // 展开编辑
                        if (editingIndex == index) {
                            Spacer(Modifier.height(12.dp))

                            OutlinedTextField(
                                value = p.name,
                                onValueChange = { newVal ->
                                    personas = personas.toMutableList().also {
                                        it[index] = p.copy(name = newVal)
                                    }
                                },
                                label = { Text("名字") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))

                            OutlinedTextField(
                                value = p.trait,
                                onValueChange = { newVal ->
                                    personas = personas.toMutableList().also {
                                        it[index] = p.copy(trait = newVal)
                                    }
                                },
                                label = { Text("性格特征") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))

                            OutlinedTextField(
                                value = p.speechStyle,
                                onValueChange = { newVal ->
                                    personas = personas.toMutableList().also {
                                        it[index] = p.copy(speechStyle = newVal)
                                    }
                                },
                                label = { Text("说话风格") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))

                            // 数值属性滑块
                            Text("怀疑敏感度: ${String.format("%.1f", p.suspicionSensitivity)}")
                            Slider(
                                value = p.suspicionSensitivity,
                                onValueChange = { newVal ->
                                    personas = personas.toMutableList().also {
                                        it[index] = p.copy(suspicionSensitivity = newVal)
                                    }
                                },
                                valueRange = 0f..1f
                            )

                            Text("虚张声势: ${String.format("%.1f", p.bluffTendency)}")
                            Slider(
                                value = p.bluffTendency,
                                onValueChange = { newVal ->
                                    personas = personas.toMutableList().also {
                                        it[index] = p.copy(bluffTendency = newVal)
                                    }
                                },
                                valueRange = 0f..1f
                            )

                            Text("情绪强度: ${String.format("%.1f", p.emotionalReactivity)}")
                            Slider(
                                value = p.emotionalReactivity,
                                onValueChange = { newVal ->
                                    personas = personas.toMutableList().also {
                                        it[index] = p.copy(emotionalReactivity = newVal)
                                    }
                                },
                                valueRange = 0f..1f
                            )
                        }
                    }
                }
            }
        }
    }
}

// 可编辑的人设数据类
data class EditablePersona(
    val id: String,
    val name: String,
    val emoji: String,
    val trait: String,
    val speechStyle: String,
    val suspicionSensitivity: Float,
    val bluffTendency: Float,
    val allianceEagerness: Float,
    val emotionalReactivity: Float,
    val voiceId: String?
)

fun AIPersona.toEditable() = EditablePersona(
    id = id, name = name, emoji = emoji,
    trait = personality.trait,
    speechStyle = personality.speechStyle,
    suspicionSensitivity = personality.suspicionSensitivity,
    bluffTendency = personality.bluffTendency,
    allianceEagerness = personality.allianceEagerness,
    emotionalReactivity = personality.emotionalReactivity,
    voiceId = voiceId
)

fun EditablePersona.toAIPersona() = AIPersona(
    id, name, emoji,
    AIPersona.Personality(trait, speechStyle,
        suspicionSensitivity, bluffTendency,
        allianceEagerness, emotionalReactivity),
    voiceId
)
