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
        if (boardConfig == null) throw new IllegalArgumentException("BoardConfig 不能为空");
        if (humanPlayerIndex < 0 || humanPlayerIndex > boardConfig.getTotalPlayers()) {
            throw new IllegalArgumentException("真人座位号越界: " + humanPlayerIndex);
        }
        if (humanRole != null && humanPlayerIndex == 0) {
            throw new IllegalArgumentException("观战模式不能指定真人角色");
        }
        this.state = new GameState();
        state.setBoardConfig(boardConfig);
        state.setCurrentRound(1);
        // 首夜从 GUARD_NIGHT 起；无守卫的板型由下方 shouldSkipCurrentPhase 跳到 WOLF_NIGHT
        state.setCurrentPhase(GameState.Phase.GUARD_NIGHT);
        state.setStartedAt(System.currentTimeMillis());

        // 12人局首夜女巫不可自救
        if (boardConfig.getTotalPlayers() == 12) {
            state.setWitchSaveAvailableRound1(true);
        }

        // 分配角色
        List<Role> roles;
        if (humanRole != null) {
            roles = roleAllocator.allocateWithFixedRole(boardConfig, humanRole);
            // 如果真人不在1号位，交换角色使其在真人指定座位上
            if (humanPlayerIndex > 1) {
                Collections.swap(roles, 0, humanPlayerIndex - 1);
            }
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

        // 初始化状态机，停在首夜起始阶段（不做 skipAndAdvance，那是阶段结束后的推进逻辑）
        this.stateMachine = new GameStateMachine(state);
        // 无守卫的板型（6/9/10人局、12人局不选守卫）跳过 GUARD_NIGHT，从 WOLF_NIGHT 开始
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

        // 重置夜晚目标
        state.resetNightTargets();

        return result;
    }

    public boolean tryFinalizeGameOver() {
        if (state.getWinner() != null) {
            if (state.getCurrentPhase() != GameState.Phase.LAST_WORDS) {
                state.setCurrentPhase(GameState.Phase.GAME_OVER);
            }
            return true;
        }
        String winner = ruleEngine.checkWinner(state);
        if (winner == null) return false;
        state.setWinner(winner);
        state.setFinishedAt(System.currentTimeMillis());
        state.setCurrentPhase(GameState.Phase.GAME_OVER);
        return true;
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

        VoteSystem.VoteResult result = voteSystem.tallyPKVotes(pkVotes, pkCandidates, policeChief, state.getAlivePlayers());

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

        // PK 仍平票则保留 pkTied，否则重置
        if (!result.isTied()) {
            stateMachine.setPkTied(false);
        }


        return result;
    }

    // ========== 猎人开枪 ==========

    /**
     * 检查猎人是否可以开枪（已死亡且非毒杀）
     */
    public boolean canHunterShoot(int hunterIndex) {
        return ruleEngine.canHunterShoot(state, hunterIndex);
    }

    /**
     * 猎人开枪
     */
    public void hunterShoot(int hunterIndex, int targetIndex) {
        nightHandler.processHunterShoot(state, hunterIndex, targetIndex);
    }

    // ========== 狼王带走一人 ==========

    /**
     * 狼王带走一名玩家
     * 当狼王被投票出局或自爆时（非毒杀），可以带走一名玩家
     *
     * @param wolfKingIndex 狼王玩家编号
     * @param targetIndex   要带走的目标玩家编号
     * @return 是否成功带走
     */
    public boolean wolfKingTakeSomeone(int wolfKingIndex, int targetIndex) {
        Player wolfKing = findPlayer(wolfKingIndex);
        if (wolfKing == null) return false;
        if (!ruleEngine.canWolfKingTakeSomeone(wolfKing)) return false;

        Player target = findPlayer(targetIndex);
        if (target == null || !target.isAlive()) return false;
        if (target.getPlayerIndex() == wolfKingIndex) return false; // 不能带走自己

        // 带走目标玩家
        target.setAlive(false);
        target.setDiedRound(state.getCurrentRound());
        target.setDiedReason("alphaKilled");
        wolfKing.setWolfKingTookSomeone(true);


        return true;
    }

    /**
     * 检查狼王是否可以带走一人
     */
    public boolean canWolfKingTakeSomeone(int wolfKingIndex) {
        Player wolfKing = findPlayer(wolfKingIndex);
        return ruleEngine.canWolfKingTakeSomeone(wolfKing);
    }

    // ========== 警徽 ==========

    /**
     * 处理警徽
     */
    public void handlePoliceBadge(int deadChiefIndex, String action, int targetIndex) {
        nightHandler.processPoliceBadge(state, deadChiefIndex, action, targetIndex);
    }

    /**
     * 设置警长（同时更新 Player 的 isPolice/hasPoliceBadge 字段）
     */
    public void setPoliceChief(int playerIndex) {
        requirePoliceBoard();
        if (state.isPoliceBadgeDestroyed()) {
            throw new IllegalStateException("警徽已撕毁，本局不能再设立警长");
        }
        Player chief = findPlayer(playerIndex);
        if (chief == null || !chief.isAlive()) {
            throw new IllegalArgumentException("警长必须是存活的玩家: " + playerIndex);
        }
        clearChiefFlags();
        state.setPoliceChief(playerIndex);
        chief.setPolice(true);
        chief.setHasPoliceBadge(true);
    }

    /**
     * 清除警长（撕毁警徽或警长死亡）
     */
    public void clearPoliceChief() {
        requirePoliceBoard();
        clearChiefFlags();
        state.setPoliceBadgeDestroyed(true);
    }

    /**
     * 转移警徽给指定玩家
     */
    public void transferPoliceBadge(int targetIndex) {
        requirePoliceBoard();
        if (state.isPoliceBadgeDestroyed()) {
            throw new IllegalStateException("警徽已撕毁，不能转移");
        }
        Integer currentChief = state.getPoliceChief();
        Player deadChief = currentChief == null ? null : findPlayer(currentChief);
        if (deadChief == null || deadChief.isAlive()) {
            throw new IllegalStateException("只有已死亡的现任警长可以移交警徽");
        }
        setPoliceChief(targetIndex);
    }

    private void requirePoliceBoard() {
        if (state.getBoardConfig() == null || state.getBoardConfig().getTotalPlayers() != 12) {
            throw new IllegalStateException("仅12人局支持警长");
        }
    }

    private void clearChiefFlags() {
        Integer oldChief = state.getPoliceChief();
        if (oldChief != null) {
            Player player = findPlayer(oldChief);
            if (player != null) {
                player.setPolice(false);
                player.setHasPoliceBadge(false);
            }
        }
        state.setPoliceChief(null);
    }

    /**
     * 设置 PK 候选人
     */
    public void setPkCandidates(List<Integer> indices) {
        state.setPkCandidates(indices);
    }

    /**
     * 清除 PK 候选人
     */
    public void clearPkCandidates() {
        state.setPkCandidates(null);
    }

    /**
     * 白天投票出局后进入遗言阶段（仅该出局玩家发表遗言，结束后轮次+1进入下一夜）
     */
    public void enterVoteOutLastWords(int playerIndex) {
        stateMachine.enterVoteOutLastWords(playerIndex);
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
        if (wolf == null || !wolf.isAlive() || (wolf.getRole() != Role.WEREWOLF && wolf.getRole() != Role.WOLF_KING)) {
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
