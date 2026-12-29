package com.werewolf.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.components.GlassCard
import com.werewolf.app.ui.theme.SetStatusBarIcons
import com.werewolf.app.ui.theme.WerewolfTheme
import kotlinx.coroutines.launch

private data class RoleEntry(
    val emoji: String,
    val name: String,
    val camp: String,
    val ability: String
)

private val roles = listOf(
    RoleEntry("🐺", "狼人", "狼人阵营", "夜间集体投票刀杀一人，白天伪装好人发言投票"),
    RoleEntry("👑", "狼王", "狼人阵营", "死亡时可带走一名玩家；被女巫毒杀或白天自爆时不可带人；夜晚自刀未被救或被猎人射杀也可带人"),
    RoleEntry("👤", "平民", "好人阵营", "无特殊技能，通过发言和投票找出狼人"),
    RoleEntry("🔮", "预言家", "好人阵营", "每晚可查验一名玩家的身份（好人/狼人）"),
    RoleEntry("🧪", "女巫", "好人阵营", "拥有一瓶解药和一瓶毒药，每晚只能使用一瓶"),
    RoleEntry("🔫", "猎人", "好人阵营", "死亡时可开枪带走一名玩家（被毒杀除外）"),
    RoleEntry("🛡️", "守卫", "好人阵营", "每晚守护一人免受狼刀，不能连续守同一人"),
    RoleEntry("🤡", "白痴", "好人阵营", "被投票出局时可亮明身份免死，但失去投票权")
)

private data class RuleItem(val title: String, val content: String)

private val basicRules = listOf(
    RuleItem("游戏流程", "夜间：守卫 → 狼人 → 预言家 → 女巫\n白天：天亮 → 首夜遗言 → 警长竞选（12人局）→ 发言 → 投票/PK"),
    RuleItem("胜利条件", "好人阵营消灭全部狼人获胜；狼人阵营杀光全部神职（屠神）或杀光全部平民（屠民）获胜。死亡技能与警徽处理完成后才最终结算"),
    RuleItem("投票规则", "最高票唯一者出局，平票进入PK；非PK候选人参与PK投票，再次平票则无人出局；12人局警长投票计1.5票"),
    RuleItem("警长与警徽", "12人局在首夜后的首日竞选警长。警长可指定发言顺序；死亡时可移交警徽或撕毁，撕毁后本局不可恢复"),
    RuleItem("遗言", "仅首夜死亡和白天投票出局者发表遗言，后续普通夜晚及白天技能连锁死亡不进入遗言"),
    RuleItem("女巫与守卫", "女巫每晚只能使用一瓶药，12人局首夜不可自救；同守同救时目标死亡；守卫不可连续两晚守护同一人")
)

private data class TipItem(val title: String, val content: String)

private val tips = listOf(
    TipItem("伪装技巧", "狼人白天要表现得像好人，注意发言逻辑自洽，不要过度表演"),
    TipItem("投票策略", "观察每轮投票走向，跟票和反票都能暴露立场信息"),
    TipItem("角色声称", "预言家首夜查验结果很关键，真假预言家的对决是游戏核心"),
    TipItem("信息收集", "认真听每个人的发言，记住关键信息和逻辑矛盾"),
    TipItem("心理博弈", "注意观察玩家的语气变化和犹豫，这些往往比内容更真实")
)

private val tabTitles = listOf("基础规则", "角色介绍", "策略技巧")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoleGuideScreen(onBack: () -> Unit) {
    SetStatusBarIcons(darkIcons = true)
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "游戏规则",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                indicator = { tabPositions ->
                    if (pagerState.currentPage < tabPositions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[pagerState.currentPage]),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            ) {
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        text = {
                            Text(
                                title,
                                fontWeight = if (pagerState.currentPage == index) FontWeight.Bold
                                else FontWeight.Normal
                            )
                        }
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> BasicRulesTab()
                    1 -> RolesTab()
                    2 -> TipsTab()
                }
            }
        }
    }
}

@Composable
private fun BasicRulesTab() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(basicRules) { rule ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = rule.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = rule.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun RolesTab() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(roles) { role ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = role.emoji,
                            fontSize = 24.sp
                        )
                        Text(
                            text = role.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        val isWolf = role.camp == "狼人阵营"
                        Box(
                            modifier = Modifier
                                .background(
                                    color = if (isWolf) MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                                    else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = role.camp,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                color = if (isWolf) WerewolfTheme.extraColors.dangerText
                                else WerewolfTheme.extraColors.successText
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = role.ability,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun TipsTab() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(tips) { tip ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = tip.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = tip.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
