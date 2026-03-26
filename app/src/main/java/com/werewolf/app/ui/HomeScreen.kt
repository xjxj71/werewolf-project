package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

@Composable
fun HomeScreen(navController: NavController) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("🐺 AI 狼人杀", fontSize = 36.sp, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(48.dp))
        
        Button(
            onClick = { navController.navigate("game_config") },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) { Text("🎮 开始游戏", fontSize = 20.sp) }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        OutlinedButton(
            onClick = { /* 观战模式 */ },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) { Text("👁️ 观战模式", fontSize = 20.sp) }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            OutlinedButton(onClick = { /* 角色图鉴 */ }) { Text("📖 角色") }
            OutlinedButton(onClick = { /* 战绩 */ }) { Text("📊 战绩") }
            OutlinedButton(onClick = { navController.navigate("settings") }) { Text("⚙️ 设置") }
        }
    }
}
