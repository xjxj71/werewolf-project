package com.werewolf.engine.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 板型配置
 */
public class BoardConfig {

    private int totalPlayers;
    private int wolfCount;
    private List<Role> roles;

    public BoardConfig() {
    }

    public BoardConfig(int totalPlayers, int wolfCount, List<Role> roles) {
        this.totalPlayers = totalPlayers;
        this.wolfCount = wolfCount;
        this.roles = new ArrayList<>(roles);
    }

    // ========== 静态工厂方法 ==========

    /**
     * 6人局：2狼 + 预言家、女巫 + 2民
     */
    public static BoardConfig create6Player() {
        List<Role> roles = Arrays.asList(
                Role.WEREWOLF, Role.WEREWOLF,
                Role.SEER, Role.WITCH,
                Role.VILLAGER, Role.VILLAGER
        );
        return new BoardConfig(6, 2, roles);
    }

    /**
     * 9人局：3狼 + 预言家、女巫、猎人 + 3民
     */
    public static BoardConfig create9Player() {
        List<Role> roles = Arrays.asList(
                Role.WEREWOLF, Role.WEREWOLF, Role.WEREWOLF,
                Role.SEER, Role.WITCH, Role.HUNTER,
                Role.VILLAGER, Role.VILLAGER, Role.VILLAGER
        );
        return new BoardConfig(9, 3, roles);
    }

    /**
     * 10人局：3狼 + 预言家、女巫、猎人 + 4民
     */
    public static BoardConfig create10Player() {
        List<Role> roles = Arrays.asList(
                Role.WEREWOLF, Role.WEREWOLF, Role.WEREWOLF,
                Role.SEER, Role.WITCH, Role.HUNTER,
                Role.VILLAGER, Role.VILLAGER, Role.VILLAGER, Role.VILLAGER
        );
        return new BoardConfig(10, 3, roles);
    }

    /**
     * 12人局：4狼 + 预言家、女巫、猎人 + (守卫/白痴) + 4民
     * 选守卫时：3小狼+1狼王 代替 4小狼
     * @param hasGuard true则第4神职为守卫（同时引入狼王），false则为白痴
     */
    public static BoardConfig create12Player(boolean hasGuard) {
        Role fourthGod = hasGuard ? Role.GUARD : Role.IDIOT;
        List<Role> wolves;
        if (hasGuard) {
            // 选守卫时：3小狼 + 1狼王
            wolves = Arrays.asList(Role.WEREWOLF, Role.WEREWOLF, Role.WEREWOLF, Role.WOLF_KING);
        } else {
            // 不选守卫时：4小狼
            wolves = Arrays.asList(Role.WEREWOLF, Role.WEREWOLF, Role.WEREWOLF, Role.WEREWOLF);
        }
        List<Role> roles = new ArrayList<>(wolves);
        roles.addAll(Arrays.asList(Role.SEER, Role.WITCH, Role.HUNTER, fourthGod));
        roles.addAll(Arrays.asList(Role.VILLAGER, Role.VILLAGER, Role.VILLAGER, Role.VILLAGER));
        return new BoardConfig(12, 4, roles);
    }

    // ========== Getters & Setters ==========

    public int getTotalPlayers() {
        return totalPlayers;
    }

    public void setTotalPlayers(int totalPlayers) {
        this.totalPlayers = totalPlayers;
    }

    public int getWolfCount() {
        return wolfCount;
    }

    public void setWolfCount(int wolfCount) {
        this.wolfCount = wolfCount;
    }

    public List<Role> getRoles() {
        return Collections.unmodifiableList(roles);
    }

    public void setRoles(List<Role> roles) {
        this.roles = new ArrayList<>(roles);
    }
}
