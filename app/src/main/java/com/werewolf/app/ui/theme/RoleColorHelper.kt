package com.werewolf.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.werewolf.engine.model.Role

object RoleColorHelper {
    fun accentColor(role: Role): Color = when (role) {
        Role.WEREWOLF -> RoleWolf
        Role.SEER -> RoleSeer
        Role.WITCH -> RoleWitch
        Role.HUNTER -> RoleHunter
        Role.GUARD -> RoleGuard
        Role.VILLAGER -> RoleVillager
        Role.IDIOT -> RoleIdiot
        Role.WOLF_KING -> RoleWolf
    }

    fun lightColor(role: Role): Color = when (role) {
        Role.WEREWOLF -> RoleWolfLight
        Role.SEER -> RoleSeerLight
        Role.WITCH -> RoleWitchLight
        Role.HUNTER -> RoleHunterLight
        Role.GUARD -> RoleGuardLight
        Role.VILLAGER -> RoleVillagerLight
        Role.IDIOT -> RoleIdiotLight
        Role.WOLF_KING -> RoleWolfLight
    }

    fun glowColor(role: Role): Color = when (role) {
        Role.WEREWOLF -> RoleWolfGlow
        Role.SEER -> RoleSeerGlow
        Role.WITCH -> RoleWitchGlow
        Role.HUNTER -> RoleHunterGlow
        Role.GUARD -> RoleGuardGlow
        Role.VILLAGER -> RoleVillagerLight
        Role.IDIOT -> RoleIdiotLight
        Role.WOLF_KING -> RoleWolfGlow
    }

    fun campLabel(role: Role): String = when (role) {
        Role.WEREWOLF, Role.WOLF_KING -> "狼人阵营"
        Role.SEER, Role.WITCH, Role.HUNTER, Role.GUARD, Role.VILLAGER, Role.IDIOT -> "好人阵营"
    }

    fun campColor(role: Role): Color = when (role) {
        Role.WEREWOLF, Role.WOLF_KING -> RoleWolf
        else -> RoleVillager
    }
}
