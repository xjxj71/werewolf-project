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
