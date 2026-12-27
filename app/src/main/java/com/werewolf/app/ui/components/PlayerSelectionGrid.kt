package com.werewolf.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.theme.WerewolfTheme

data class PlayerSlotData(
    val index: Int,
    val emoji: String,
    val name: String,
    val isDead: Boolean = false
)

private val SlotShape = RoundedCornerShape(10.dp)

@Composable
fun PlayerSelectionGrid(
    players: List<PlayerSlotData>,
    selectedIndex: Int? = null,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val extra = WerewolfTheme.extraColors

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(players, key = { it.index }) { player ->
            val isSelected = selectedIndex == player.index
            val borderColor = if (isSelected) colors.primary else Color.Transparent
            val bgColor = if (isSelected) extra.cardHover else colors.surfaceVariant
            val slotAlpha = if (player.isDead) 0.3f else 1f

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .alpha(slotAlpha)
                    .then(
                        if (isSelected) Modifier.shadow(
                            elevation = 6.dp,
                            shape = SlotShape,
                            ambientColor = colors.primary,
                            spotColor = colors.primary
                        ) else Modifier
                    )
                    .background(bgColor, SlotShape)
                    .border(2.dp, borderColor, SlotShape)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${player.index}号，${player.name}" +
                                if (player.isDead) "，已出局" else if (isSelected) "，已选中" else "，可选择"
                        selected = isSelected
                    }
                    .then(
                        if (!player.isDead) Modifier.clickable(role = Role.Button) { onSelect(player.index) }
                        else Modifier
                    )
                    .padding(horizontal = 4.dp, vertical = 10.dp)
            ) {
                Text(
                    text = player.emoji,
                    fontSize = 22.sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = player.name,
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${player.index}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
