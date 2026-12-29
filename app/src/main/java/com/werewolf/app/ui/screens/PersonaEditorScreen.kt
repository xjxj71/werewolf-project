package com.werewolf.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.EditablePersona
import com.werewolf.app.ui.components.GlassCard
import com.werewolf.app.ui.components.WerewolfPrimaryButton
import com.werewolf.app.ui.components.WerewolfSecondaryButton
import com.werewolf.app.ui.loadPersonasFromPrefs
import com.werewolf.app.ui.savePersonasToPrefs
import com.werewolf.app.ui.toAIPersona
import com.werewolf.app.ui.toEditable
import com.werewolf.app.ui.theme.SetStatusBarIcons
import com.werewolf.app.ui.theme.WerewolfTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonaEditorScreen(onBack: () -> Unit) {
    SetStatusBarIcons(darkIcons = true)
    val context = LocalContext.current
    var personas by remember {
        mutableStateOf(loadPersonasFromPrefs(context).map { it.toEditable() })
    }
    var expandedIndex by remember { mutableIntStateOf(-1) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "AI 人设编辑",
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
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item { Spacer(modifier = Modifier.height(4.dp)) }

                itemsIndexed(personas) { index, persona ->
                    val isExpanded = expandedIndex == index
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedIndex = if (isExpanded) -1 else index
                            }
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = persona.emoji,
                                        fontSize = 24.sp
                                    )
                                    Text(
                                        text = persona.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp
                                    else Icons.Default.KeyboardArrowDown,
                                    contentDescription = if (isExpanded) "收起" else "展开",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = persona.name,
                                        onValueChange = { newVal ->
                                            personas = personas.toMutableList().also {
                                                it[index] = persona.copy(name = newVal)
                                            }
                                        },
                                        label = { Text("名字") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    )
                                    OutlinedTextField(
                                        value = persona.trait,
                                        onValueChange = { newVal ->
                                            personas = personas.toMutableList().also {
                                                it[index] = persona.copy(trait = newVal)
                                            }
                                        },
                                        label = { Text("性格特征") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    )
                                    OutlinedTextField(
                                        value = persona.speechStyle,
                                        onValueChange = { newVal ->
                                            personas = personas.toMutableList().also {
                                                it[index] = persona.copy(speechStyle = newVal)
                                            }
                                        },
                                        label = { Text("说话风格") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    )

                                    SliderField(
                                        label = "怀疑度",
                                        value = persona.suspicionSensitivity,
                                        onValueChange = { v ->
                                            personas = personas.toMutableList().also {
                                                it[index] = persona.copy(suspicionSensitivity = v)
                                            }
                                        }
                                    )
                                    SliderField(
                                        label = "虚张声势",
                                        value = persona.bluffTendency,
                                        onValueChange = { v ->
                                            personas = personas.toMutableList().also {
                                                it[index] = persona.copy(bluffTendency = v)
                                            }
                                        }
                                    )
                                    SliderField(
                                        label = "情绪化",
                                        value = persona.emotionalReactivity,
                                        onValueChange = { v ->
                                            personas = personas.toMutableList().also {
                                                it[index] = persona.copy(emotionalReactivity = v)
                                            }
                                        }
                                    )

                                    WerewolfSecondaryButton(
                                        onClick = {
                                            val defaults = loadPersonasFromPrefs(context)
                                                .map { it.toEditable() }
                                            if (index < defaults.size) {
                                                personas = personas.toMutableList().also {
                                                    it[index] = defaults[index]
                                                }
                                            }
                                        },
                                        text = "重置此角色"
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }

            Column(modifier = Modifier.padding(16.dp)) {
                WerewolfPrimaryButton(
                    onClick = {
                        savePersonasToPrefs(context, personas.map { it.toAIPersona() })
                    },
                    text = "保存"
                )
            }
        }
    }
}

@Composable
private fun SliderField(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = String.format("%.1f", value),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1f,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
