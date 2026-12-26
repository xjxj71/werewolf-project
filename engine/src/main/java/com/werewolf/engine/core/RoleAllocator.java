package com.werewolf.engine.core;

import com.werewolf.engine.model.BoardConfig;
import com.werewolf.engine.model.Player;
import com.werewolf.engine.model.Role;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 角色分配器
 * 负责随机洗牌分配角色给各玩家
 */
public class RoleAllocator {

    /**
     * 随机分配角色（不指定真人玩家）
     */
    public List<Role> allocate(BoardConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("BoardConfig 不能为空");
        }
        List<Role> roleList = new ArrayList<>(config.getRoles());
        Collections.shuffle(roleList);
        return roleList;
    }

    /**
     * 分配角色，指定真人玩家的角色
     * 先把真人角色放到指定位置，其余随机分配
     */
    public List<Role> allocateWithFixedRole(BoardConfig config, Role humanRole) {
        if (config == null) {
            throw new IllegalArgumentException("BoardConfig 不能为空");
        }
        if (humanRole == null) {
            throw new IllegalArgumentException("humanRole 不能为 null");
        }

        List<Role> allRoles = new ArrayList<>(config.getRoles());
        if (!allRoles.contains(humanRole)) {
            throw new IllegalArgumentException("板型中不包含指定角色: " + humanRole);
        }
        // 从角色列表中移除一个真人角色
        allRoles.remove(humanRole);
        // 剩余角色随机
        Collections.shuffle(allRoles);
        // 真人角色放第一个位置
        allRoles.add(0, humanRole);
        return allRoles;
    }

    /**
     * 随机分配角色
     *
     * @param config           板型配置
     * @param humanPlayerIndex 人类玩家编号（1-based），对应玩家设为 isHuman=true
     * @return 分配好的玩家列表（playerIndex 从 1 开始）
     */
    public List<Player> allocate(BoardConfig config, int humanPlayerIndex) {
        if (config == null) {
            throw new IllegalArgumentException("BoardConfig 不能为空");
        }

        List<Role> roleList = new ArrayList<>(config.getRoles());
        Collections.shuffle(roleList);

        List<Player> players = new ArrayList<>();
        for (int i = 0; i < roleList.size(); i++) {
            int index = i + 1;
            boolean isHuman = (index == humanPlayerIndex);
            String personaId = null; // 暂设为 null，后续由调用方指定
            Player player = new Player(index, isHuman, roleList.get(i), personaId);
            players.add(player);
        }

        return players;
    }
}
