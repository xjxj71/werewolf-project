package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.werewolf.engine.model.Role

data class RoleInfo(
    val role: Role,
    val skills: List<String>,
    val tips: String
)

private val allRoles = listOf(
    RoleInfo(Role.WEREWOLF, listOf("夜间集体投票刀杀一人", "白天伪装好人发言投票"), "演技是关键！装得像好人就赢了"),
    RoleInfo(Role.SEER, listOf("每晚查验一人身份（狼/好人）"), "首夜查验建议从身边人开始，发言要谨慎不要暴露太早"),
    RoleInfo(Role.WITCH, listOf("一瓶解药（救人）", "一瓶毒药（毒人）", "每晚只能用一瓶药"), "解药留给关键人物，毒药留给疑似狼人"),
    RoleInfo(Role.HUNTER, listOf("死亡时可开枪带走一人", "被毒杀不可开枪"), "临死前带走你最怀疑的人"),
    RoleInfo(Role.GUARD, listOf("每晚守护一人免受狼刀", "不能连续两晚守同一人"), "猜狼人要刀谁，守住了就是神操作"),
    RoleInfo(Role.IDIOT, listOf("被投票出局可亮身份免死", "失去投票权但仍存活"), "被投出去时亮身份保命，但别太早暴露"),
    RoleInfo(Role.VILLAGER, listOf("无特殊技能"), "认真听发言、找逻辑漏洞、投票出狼人")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoleGuideScreen(navController: NavController) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("📖 角色图鉴") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(allRoles) { info ->
                RoleCard(info)
            }
        }
    }
}

@Composable
private fun RoleCard(info: RoleInfo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when (info.role.camp) {
                "wolf" -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            }
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "${info.role.emoji} ${info.role.displayName}",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "阵营：${if (info.role.camp == "wolf") "🐺 狼人" else "😇 好人"}",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Text("技能：", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            info.skills.forEach { skill ->
                Text("• $skill", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text("💡 ${info.tips}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
