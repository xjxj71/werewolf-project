package com.werewolf.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.theme.SetStatusBarIcons
import com.werewolf.app.ui.theme.WerewolfTheme

private data class BoardOption(val count: Int, val label: String)

private val boardOptions = listOf(
    BoardOption(6, "6人"),
    BoardOption(9, "9人"),
    BoardOption(10, "10人"),
    BoardOption(12, "12人")
)

private data class RoleToggle(
    val emoji: String,
    val name: String,
    val defaultOn: Boolean,
    val alwaysOn: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameConfigScreen(
    onBack: () -> Unit,
    isSpectator: Boolean = false,
    onNext: (boardSize: Int, hasGuard: Boolean, perspective: String) -> Unit
) {
    SetStatusBarIcons(darkIcons = true)
    var selectedBoard by remember { mutableIntStateOf(12) }
    var selectedPerspective by remember { mutableStateOf("civilian") }
    val roleStates = remember {
        mutableStateMapOf(
            "seer" to true,
            "witch" to true,
            "hunter" to true,
            "guard" to false,
            "idiot" to true
        )
    }

    val guardOn = roleStates["guard"] == true
    val roles = remember(selectedBoard, guardOn) {
        buildList {
            add(RoleToggle("🔮", "预言家", true, alwaysOn = true))
            add(RoleToggle("🧪", "女巫", true, alwaysOn = true))
            if (selectedBoard >= 9) add(RoleToggle("🔫", "猎人", true, alwaysOn = true))
            if (selectedBoard >= 12) {
                add(RoleToggle("🛡️", "守卫", false))
                add(RoleToggle("🤡", "白痴", false))
                if (roleStates["guard"] == true) {
                    add(RoleToggle("🐺👑", "狼王", true, alwaysOn = true))
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
            }
            Text(
                text = "游戏设置",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.padding(24.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Text(
                "选择人数",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                boardOptions.forEach { option ->
                    val isSelected = selectedBoard == option.count
                    val scale by animateFloatAsState(
                        targetValue = if (isSelected) 1.05f else 1f,
                        animationSpec = tween(250),
                        label = "cardScale"
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        animationSpec = tween(250),
                        label = "cardBorder"
                    )
                    val bgColor by animateColorAsState(
                        targetValue = if (isSelected)
                            WerewolfTheme.extraColors.cardHover
                        else
                            MaterialTheme.colorScheme.surfaceVariant,
                        animationSpec = tween(250),
                        label = "cardBg"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .scale(scale)
                            .shadow(if (isSelected) 4.dp else 2.dp, RoundedCornerShape(14.dp))
                            .clip(RoundedCornerShape(14.dp))
                            .background(bgColor)
                            .border(2.dp, borderColor, RoundedCornerShape(14.dp))
                            .clickable { selectedBoard = option.count }
                            .padding(vertical = 16.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${option.count}",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                option.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text(
                text = when (selectedBoard) {
                    6 -> "2狼 · 2神 · 2民"
                    9 -> "3狼 · 3神 · 3民"
                    10 -> "3狼 · 3神 · 4民"
                    else -> if (guardOn) "4狼（含狼王）· 4神（含守卫）· 4民 · 含警长竞选"
                    else "4狼 · 4神（含白痴）· 4民 · 含警长竞选"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (isSpectator) {
                Text(
                    "观战视角",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                val perspectiveOptions = listOf(
                    "civilian" to "平民视角",
                    "god" to "上帝视角",
                    "wolf" to "狼人视角",
                    "seer" to "预言家视角",
                    "witch" to "女巫视角"
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        perspectiveOptions.take(3).forEach { (id, label) ->
                            FilterChip(
                                selected = selectedPerspective == id,
                                onClick = { selectedPerspective = id },
                                label = { Text(label, fontSize = 13.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        perspectiveOptions.drop(3).forEach { (id, label) ->
                            FilterChip(
                                selected = selectedPerspective == id,
                                onClick = { selectedPerspective = id },
                                label = { Text(label, fontSize = 13.sp) }
                            )
                        }
                    }
                }
                Text(
                    text = when (selectedPerspective) {
                        "civilian" -> "平民视角：只知道白天公开信息，看不到任何夜间行动"
                        "god" -> "上帝视角：可以看到狼人、预言家、女巫等全部夜间信息"
                        "wolf" -> "狼人视角：可以看到狼人讨论和袭击目标"
                        "seer" -> "预言家视角：可以看到预言家的查验目标与结果"
                        "witch" -> "女巫视角：可以看到女巫的用药信息"
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Spacer(modifier = Modifier.height(24.dp))
            }

            Text(
                "角色配置",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            roles.forEach { role ->
                // 第四神合并为单个单选分段行，跳过一次重复的“白痴”行
                if (role.name == "白痴") return@forEach

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .shadow(2.dp, RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (role.alwaysOn) "${role.emoji} ${role.name}" else "${role.emoji} 第四神",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    if (role.alwaysOn) {
                        Text(
                            "固定",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        SingleChoiceSegmentedButtonRow {
                            SegmentedButton(
                                selected = roleStates["guard"] == true,
                                onClick = {
                                    roleStates["guard"] = true
                                    roleStates["idiot"] = false
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                            ) {
                                Text("守卫", maxLines = 1)
                            }
                            SegmentedButton(
                                selected = roleStates["idiot"] == true,
                                onClick = {
                                    roleStates["idiot"] = true
                                    roleStates["guard"] = false
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                            ) {
                                Text("白痴", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.padding(16.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = {
                    val hasGuard = roleStates["guard"] == true
                    onNext(selectedBoard, hasGuard, selectedPerspective)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text(if (isSpectator) "开始观战 →" else "选择座位 →", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
