package com.werewolf.engine;

import com.werewolf.engine.core.*;
import com.werewolf.engine.model.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 游戏引擎门面
 * 封装状态机、规则引擎、夜间处理器、投票系统、角色分配
 * 是 Android 层调用游戏逻辑的唯一入口
 */
public class GameEngine {

    private GameState state;
    private GameStateMachine stateMachine;
    private final RuleEngine ruleEngine;
    private final NightActionHandler nightHandler;
    private final VoteSystem voteSystem;
    private final RoleAllocator roleAllocator;

    public GameEngine() {
        this.ruleEngine = new RuleEngine();
        this.nightHandler = new NightActionHandler(ruleEngine);
        this.voteSystem = new VoteSystem();
        this.roleAllocator = new RoleAllocator();
    }

    // ========== 游戏初始化 ==========

    /**
     * 创建新游戏
     *
     * @param boardConfig    板型配置
     * @param humanPlayerIndex 真人玩家编号（1-based）
     * @param humanRole      真人玩家角色（null = 随机分配）
     * @return 游戏状态
     */
    public GameState newGame(BoardConfig boardConfig, int humanPlayerIndex, Role humanRole) {
        this.state = new GameState();
        state.setBoardConfig(boardConfig);
        state.setCurrentRound(1);
        state.setCurrentPhase(GameState.Phase.WOLF_NIGHT);
        state.setStartedAt(System.currentTimeMillis());

        // 12人局首夜女巫不可自救
        if (boardConfig.getTotalPlayers() == 12) {
            state.setWitchSaveAvailableRound1(true);
        }

        // 分配角色
        List<Role> roles;
        if (humanRole != null) {
            roles = roleAllocator.allocateWithFixedRole(boardConfig, humanRole);
        } else {
            roles = roleAllocator.allocate(boardConfig);
        }

        // 创建玩家列表
        List<Player> players = new ArrayList<>();
        for (int i = 0; i < boardConfig.getTotalPlayers(); i++) {
            boolean isHuman = (i + 1 == humanPlayerIndex);
            Player p = new Player(i + 1, isHuman, roles.get(i), null);
            players.add(p);
        }
        state.setPlayers(players);

        // 初始化状态机，停在 WOLF_NIGHT（不做 skipAndAdvance，那是阶段结束后的推进逻辑）
        this.stateMachine = new GameStateMachine(state);
        // 6人局无守卫时跳过GUARD_NIGHT，否则从GUARD_NIGHT开始
        if (stateMachine.shouldSkipCurrentPhase()) {
            stateMachine.nextPhase();
        }

        return state;
    }

    // ========== 获取当前状态 ==========

    public GameState getState() {
        return state;
    }

    public GameStateMachine getStateMachine() {
        return stateMachine;
    }

    // ========== 夜晚行动 ==========

    /**
     * 狼人刀人
     */
    public void wolfKill(int targetIndex) {
        nightHandler.processWolfKill(state, targetIndex);
    }

    /**
     * 守卫守护
     */
    public void guardProtect(int targetIndex) {
        nightHandler.processGuardProtect(state, targetIndex);
    }

    /**
     * 检查守卫是否可以守护指定目标
     */
    public boolean canGuardProtect(int targetIndex) {
        return ruleEngine.canGuardProtect(state, targetIndex);
    }

    /**
     * 预言家查验
     * @return "wolf" 或 "good"
     */
    public String seerCheck(int targetIndex) {
        return nightHandler.processSeerCheck(state, targetIndex);
    }

    /**
     * 女巫救人
     * @return 是否成功
     */
    public boolean witchSave(int targetIndex) {
        return nightHandler.processWitchSave(state, targetIndex);
    }

    /**
     * 女巫毒人
     */
    public void witchPoison(int targetIndex) {
        nightHandler.processWitchPoison(state, targetIndex);
    }

    // ========== 阶段推进 ==========

    /**
     * 推进到下一阶段（自动跳过不需要的阶段）
     */
    public GameState.Phase advancePhase() {
        return stateMachine.skipAndAdvance();
    }

    /**
     * 推进到下一阶段（不自动跳过）
     */
    public GameState.Phase nextPhase() {
        return stateMachine.nextPhase();
    }

    /**
     * 结算夜晚结果
     * 在所有夜间行动完成后调用
     *
     * @return 夜晚结算结果
     */
    public RuleEngine.NightResult resolveNight() {
        RuleEngine.NightResult result = ruleEngine.resolveNight(state);

        // 检查游戏是否结束
        String winner = ruleEngine.checkWinner(state);
        if (winner != null) {
            state.setWinner(winner);
            state.setCurrentPhase(GameState.Phase.GAME_OVER);
            state.setFinishedAt(System.currentTimeMillis());
        }

        // 重置夜晚目标
        state.resetNightTargets();

        return result;
    }

    // ========== 投票 ==========

    /**
     * 处理投票结果
     *
     * @param votes 投票记录
     * @return 投票结果（包含是否平票）
     */
    public VoteSystem.VoteResult handleVotes(List<VoteRecord> votes) {
        Player policeChief = null;
        if (state.getPoliceChief() != null) {
            for (Player p : state.getPlayers()) {
                if (p.getPlayerIndex() == state.getPoliceChief()) {
                    policeChief = p;
                    break;
                }
            }
        }

        VoteSystem.VoteResult result = voteSystem.tallyVotes(votes, policeChief, state.getAlivePlayers());

        if (result.isTied()) {
            stateMachine.setPkTied(true);
        } else if (!result.getTopCandidates().isEmpty()) {
            // 投票出局
            Player votedOut = result.getTopCandidates().get(0);
            votedOut.setAlive(false);
            votedOut.setDiedRound(state.getCurrentRound());
            votedOut.setDiedReason("voted");

            // 检查白痴
            if (votedOut.getRole() == Role.IDIOT) {
                // 白痴亮身份免死
                nightHandler.processIdiotReveal(state, votedOut.getPlayerIndex());
            }

            // 检查猎人
            if (votedOut.getRole() == Role.HUNTER && ruleEngine.canHunterShoot(state, votedOut.getPlayerIndex())) {
                // 猎人需要选择开枪目标，由外部处理
            }

            // 检查警长
            if (state.getPoliceChief() != null && state.getPoliceChief() == votedOut.getPlayerIndex()) {
                // 警长需要处理警徽，由外部处理
            }
        }

        // 检查游戏结束
        String winner = ruleEngine.checkWinner(state);
        if (winner != null) {
            state.setWinner(winner);
            state.setCurrentPhase(GameState.Phase.GAME_OVER);
            state.setFinishedAt(System.currentTimeMillis());
        }

        return result;
    }

    /**
     * PK投票
     */
    public VoteSystem.VoteResult handlePKVotes(List<VoteRecord> pkVotes, List<Player> pkCandidates) {
        Player policeChief = null;
        if (state.getPoliceChief() != null) {
            for (Player p : state.getPlayers()) {
                if (p.getPlayerIndex() == state.getPoliceChief()) {
                    policeChief = p;
                    break;
                }
            }
        }

        VoteSystem.VoteResult result = voteSystem.tallyPKVotes(pkVotes, pkCandidates, policeChief);

        if (!result.getTopCandidates().isEmpty()) {
            Player votedOut = result.getTopCandidates().get(0);
            votedOut.setAlive(false);
            votedOut.setDiedRound(state.getCurrentRound());
            votedOut.setDiedReason("voted");

            // 检查白痴PK投票出局翻牌免死
            if (votedOut.getRole() == Role.IDIOT) {
                nightHandler.processIdiotReveal(state, votedOut.getPlayerIndex());
            }

            // 检查猎人PK投票出局开枪
            if (votedOut.getRole() == Role.HUNTER && ruleEngine.canHunterShoot(state, votedOut.getPlayerIndex())) {
                // 猎人需要选择开枪目标，由外部处理
            }

            // 检查警长PK投票出局处理警徽
            if (state.getPoliceChief() != null && state.getPoliceChief() == votedOut.getPlayerIndex()) {
                // 警长需要处理警徽，由外部处理
            }
        }

        stateMachine.setPkTied(false);

        // 检查游戏结束
        String winner = ruleEngine.checkWinner(state);
        if (winner != null) {
            state.setWinner(winner);
            state.setCurrentPhase(GameState.Phase.GAME_OVER);
            state.setFinishedAt(System.currentTimeMillis());
        }

        return result;
    }

    // ========== 猎人开枪 ==========

    /**
     * 猎人开枪
     */
    public void hunterShoot(int hunterIndex, int targetIndex) {
        nightHandler.processHunterShoot(state, hunterIndex, targetIndex);

        String winner = ruleEngine.checkWinner(state);
        if (winner != null) {
            state.setWinner(winner);
            state.setCurrentPhase(GameState.Phase.GAME_OVER);
            state.setFinishedAt(System.currentTimeMillis());
        }
    }

    // ========== 警徽 ==========

    /**
     * 处理警徽
     */
    public void handlePoliceBadge(int deadChiefIndex, String action, int targetIndex) {
        nightHandler.processPoliceBadge(state, deadChiefIndex, action, targetIndex);
    }

    // ========== 查询 ==========

    /** 获取指定角色的存活玩家 */
    public Player getPlayerByRole(Role role) {
        for (Player p : state.getPlayers()) {
            if (p.getRole() == role && p.isAlive()) {
                return p;
            }
        }
        return null;
    }

    /**
     * 获取可投票目标（存活且不是自己的玩家）
     */
    public List<Player> getVotableTargets(int selfIndex) {
        List<Player> targets = new ArrayList<>();
        for (Player p : state.getPlayers()) {
            if (p.isAlive() && p.getPlayerIndex() != selfIndex) {
                targets.add(p);
            }
        }
        return targets;
    }

    /**
     * 获取随机存活目标（排除自己）
     */
    public int getRandomTarget(int selfIndex) {
        List<Player> targets = getVotableTargets(selfIndex);
        if (targets.isEmpty()) return -1;
        Collections.shuffle(targets);
        return targets.get(0).getPlayerIndex();
    }

    /**
     * 获取随机存活目标（包含自己，用于狼人自刀）
     */
    public int getRandomTargetIncludingSelf(int selfIndex) {
        List<Player> targets = new ArrayList<>();
        for (Player p : state.getPlayers()) {
            if (p.isAlive()) {
                targets.add(p);
            }
        }
        if (targets.isEmpty()) return -1;
        Collections.shuffle(targets);
        return targets.get(0).getPlayerIndex();
    }

    /**
     * 狼人自爆 — 白天讨论阶段狼人主动亮身份出局，直接跳到黑夜
     *
     * @param wolfIndex 自爆的狼人编号
     * @return 是否自爆成功
     */
    public boolean wolfExplode(int wolfIndex) {
        Player wolf = findPlayer(wolfIndex);
        if (wolf == null || !wolf.isAlive() || wolf.getRole() != Role.WEREWOLF) {
            return false;
        }
        // 只能在白天发言或投票阶段自爆
        GameState.Phase phase = state.getCurrentPhase();
        if (phase != GameState.Phase.DAY_SPEECH && phase != GameState.Phase.VOTING) {
            return false;
        }

        // 自爆狼人当场出局
        wolf.setAlive(false);
        wolf.setDiedRound(state.getCurrentRound());
        wolf.setDiedReason("exploded");

        state.setWolfExploded(true);
        state.setExplodedWolfIndex(wolfIndex);

        // 检查游戏结束
        String winner = ruleEngine.checkWinner(state);
        if (winner != null) {
            state.setWinner(winner);
            state.setCurrentPhase(GameState.Phase.GAME_OVER);
            state.setFinishedAt(System.currentTimeMillis());
        }

        // 重置夜晚目标
        state.resetNightTargets();

        return true;
    }

    private Player findPlayer(int playerIndex) {
        for (Player p : state.getPlayers()) {
            if (p.getPlayerIndex() == playerIndex) {
                return p;
            }
        }
        return null;
    }
}
