package com.werewolf.engine;

import com.werewolf.engine.core.VoteSystem;
import com.werewolf.engine.model.BoardConfig;
import com.werewolf.engine.model.GameState;
import com.werewolf.engine.model.Player;
import com.werewolf.engine.model.Role;
import com.werewolf.engine.model.VoteRecord;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/**
 * 狼王带人 / 猎人开枪 / 白痴翻牌 / 狼人自爆 规则测试
 */
public class WolfKingHunterIdiotTest {

    private GameEngine newGuardBoardGame(Role humanRole) {
        GameEngine engine = new GameEngine();
        engine.newGame(BoardConfig.create12Player(true), 1, humanRole);
        return engine;
    }

    /** 让所有存活玩家（除目标外）投票放逐 targetIndex */
    private VoteSystem.VoteResult voteOutAll(GameEngine engine, int targetIndex) {
        List<VoteRecord> votes = new ArrayList<>();
        for (Player p : engine.getState().getAlivePlayers()) {
            if (p.getPlayerIndex() == targetIndex) continue;
            VoteRecord v = new VoteRecord();
            v.setVoterIndex(p.getPlayerIndex());
            v.setTargetIndex(targetIndex);
            votes.add(v);
        }
        return engine.handleVotes(votes);
    }

    // ========== 狼王 ==========

    @Test
    public void wolfKingVotedOutCanTakeSomeone() {
        GameEngine engine = newGuardBoardGame(Role.WOLF_KING);
        int kingIdx = 1; // 固定角色在 1 号位

        voteOutAll(engine, kingIdx);
        Player king = engine.getState().getPlayers().get(0);
        assertFalse(king.isAlive());
        assertEquals("voted", king.getDiedReason());

        assertTrue(engine.canWolfKingTakeSomeone(kingIdx));
    }

    @Test
    public void wolfKingTakeSomeoneKillsTargetWithAlphaKilledReason() {
        GameEngine engine = newGuardBoardGame(Role.WOLF_KING);
        int kingIdx = 1;
        voteOutAll(engine, kingIdx);

        Player victim = engine.getPlayerByRole(Role.VILLAGER);
        assertTrue(engine.wolfKingTakeSomeone(kingIdx, victim.getPlayerIndex()));

        assertFalse(victim.isAlive());
        assertEquals("alphaKilled", victim.getDiedReason());
        assertTrue(engine.getState().getPlayers().get(0).isWolfKingTookSomeone());
    }

    @Test
    public void wolfKingCannotTakeSelfOrDeadTarget() {
        GameEngine engine = newGuardBoardGame(Role.WOLF_KING);
        int kingIdx = 1;
        voteOutAll(engine, kingIdx);

        assertFalse(engine.wolfKingTakeSomeone(kingIdx, kingIdx));

        Player deadTarget = engine.getPlayerByRole(Role.SEER);
        deadTarget.setAlive(false);
        assertFalse(engine.wolfKingTakeSomeone(kingIdx, deadTarget.getPlayerIndex()));
    }

    @Test
    public void wolfKingCanOnlyTakeOnce() {
        GameEngine engine = newGuardBoardGame(Role.WOLF_KING);
        int kingIdx = 1;
        voteOutAll(engine, kingIdx);

        Player victim = engine.getPlayerByRole(Role.VILLAGER);
        assertTrue(engine.wolfKingTakeSomeone(kingIdx, victim.getPlayerIndex()));
        assertFalse(engine.canWolfKingTakeSomeone(kingIdx));

        Player another = engine.getPlayerByRole(Role.SEER);
        assertFalse(engine.wolfKingTakeSomeone(kingIdx, another.getPlayerIndex()));
    }

    @Test
    public void poisonedWolfKingCannotTakeSomeone() {
        GameEngine engine = newGuardBoardGame(null);
        Player king = engine.getPlayerByRole(Role.WOLF_KING);

        engine.witchPoison(king.getPlayerIndex());
        engine.resolveNight();

        assertEquals("poisoned", king.getDiedReason());
        assertFalse(engine.canWolfKingTakeSomeone(king.getPlayerIndex()));
    }

    // ========== 猎人 ==========

    @Test
    public void hunterKilledByWolfCanShoot() {
        GameEngine engine = newGuardBoardGame(null);
        Player hunter = engine.getPlayerByRole(Role.HUNTER);
        Player victim = engine.getPlayerByRole(Role.VILLAGER);

        engine.wolfKill(hunter.getPlayerIndex());
        engine.resolveNight();
        assertEquals("killed", hunter.getDiedReason());

        assertTrue(engine.canHunterShoot(hunter.getPlayerIndex()));
        engine.hunterShoot(hunter.getPlayerIndex(), victim.getPlayerIndex());
        assertFalse(victim.isAlive());
        assertEquals("shot", victim.getDiedReason());
    }

    @Test
    public void poisonedHunterCannotShoot() {
        GameEngine engine = newGuardBoardGame(null);
        Player hunter = engine.getPlayerByRole(Role.HUNTER);

        engine.witchPoison(hunter.getPlayerIndex());
        engine.resolveNight();

        assertFalse(engine.canHunterShoot(hunter.getPlayerIndex()));
    }

    // ========== 白痴 ==========

    @Test
    public void idiotVotedOutSurvivesAndLosesVoteRight() {
        GameEngine engine = new GameEngine();
        // 无守卫 12 人板含白痴
        engine.newGame(BoardConfig.create12Player(false), 1, Role.IDIOT);
        Player idiot = engine.getState().getPlayers().get(0);

        VoteSystem.VoteResult result = voteOutAll(engine, 1);
        assertFalse(result.isTied());
        assertEquals(1, result.getTopCandidates().get(0).getPlayerIndex());

        // 白痴翻牌：存活、被标记、失去投票权
        assertTrue(idiot.isAlive());
        assertTrue(idiot.isIdiotRevealed());
        assertFalse(idiot.canVote());
    }

    // ========== 自爆 ==========

    @Test
    public void wolfExplodeOnlyAllowedInDayPhases() {
        GameEngine engine = newGuardBoardGame(Role.WEREWOLF);
        Player wolf = engine.getState().getPlayers().get(0);

        // 夜晚不能自爆
        engine.getState().setCurrentPhase(GameState.Phase.WOLF_NIGHT);
        assertFalse(engine.wolfExplode(wolf.getPlayerIndex()));

        // 白天发言阶段可以
        engine.getState().setCurrentPhase(GameState.Phase.DAY_SPEECH);
        assertTrue(engine.wolfExplode(wolf.getPlayerIndex()));
        assertFalse(wolf.isAlive());
        assertEquals("exploded", wolf.getDiedReason());
        assertTrue(engine.getState().isWolfExploded());
    }

    @Test
    public void villagerCannotExplode() {
        GameEngine engine = newGuardBoardGame(Role.VILLAGER);
        Player villager = engine.getState().getPlayers().get(0);

        engine.getState().setCurrentPhase(GameState.Phase.DAY_SPEECH);
        assertFalse(engine.wolfExplode(villager.getPlayerIndex()));
        assertTrue(villager.isAlive());
    }

    // ========== 预言家查验历史 ==========

    @Test
    public void seerCheckRecordsHistory() {
        GameEngine engine = newGuardBoardGame(null);
        Player wolf = engine.getPlayerByRole(Role.WEREWOLF);
        Player villager = engine.getPlayerByRole(Role.VILLAGER);

        assertEquals("wolf", engine.seerCheck(wolf.getPlayerIndex()));
        assertEquals("good", engine.seerCheck(villager.getPlayerIndex()));

        GameState state = engine.getState();
        assertEquals(2, state.getSeerChecks().size());
        assertEquals(wolf.getPlayerIndex(), state.getSeerChecks().get(0).getTargetIndex());
        assertEquals("wolf", state.getSeerChecks().get(0).getCamp());
        assertEquals(1, state.getSeerChecks().get(0).getRound());
        assertEquals("good", state.getSeerChecks().get(1).getCamp());
    }
}
