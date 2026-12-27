package com.werewolf.engine;

import com.werewolf.engine.core.RuleEngine;
import com.werewolf.engine.model.BoardConfig;
import com.werewolf.engine.model.GameState;
import com.werewolf.engine.model.Player;
import com.werewolf.engine.model.Role;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * 夜晚结算测试：狼刀 / 守卫 / 女巫 / 同守同救 / 毒杀 / 胜负判定
 */
public class NightResolutionTest {

    private GameEngine newGuardBoard() {
        return new GameEngine();
    }

    /** 每个测试都新建 12 人守卫板（含守卫/狼王） */
    private GameEngine freshEngine() {
        GameEngine engine = new GameEngine();
        engine.newGame(BoardConfig.create12Player(true), 1, null);
        return engine;
    }

    @Test
    public void wolfKillWithoutProtectionVictimDies() {
        GameEngine engine = freshEngine();
        Player victim = engine.getPlayerByRole(Role.VILLAGER);

        engine.wolfKill(victim.getPlayerIndex());
        RuleEngine.NightResult result = engine.resolveNight();

        assertEquals(1, result.getDeadPlayers().size());
        assertFalse(victim.isAlive());
        assertEquals("killed", victim.getDiedReason());
    }

    @Test
    public void guardProtectsVictimFromWolfKill() {
        GameEngine engine = freshEngine();
        Player victim = engine.getPlayerByRole(Role.VILLAGER);

        engine.wolfKill(victim.getPlayerIndex());
        engine.guardProtect(victim.getPlayerIndex());
        RuleEngine.NightResult result = engine.resolveNight();

        assertEquals(0, result.getDeadPlayers().size());
        assertTrue(victim.isAlive());
    }

    @Test
    public void witchSaveProtectsVictimFromWolfKill() {
        GameEngine engine = freshEngine();
        Player victim = engine.getPlayerByRole(Role.VILLAGER);

        engine.wolfKill(victim.getPlayerIndex());
        assertTrue(engine.witchSave(victim.getPlayerIndex()));
        RuleEngine.NightResult result = engine.resolveNight();

        assertEquals(0, result.getDeadPlayers().size());
        assertTrue(victim.isAlive());
        assertTrue(engine.getState().isWitchSaveUsed());
    }

    @Test
    public void guardAndWitchBothSaveVictimDies() {
        // 标准规则：同守同救，该玩家死亡
        GameEngine engine = freshEngine();
        Player victim = engine.getPlayerByRole(Role.VILLAGER);

        engine.wolfKill(victim.getPlayerIndex());
        engine.guardProtect(victim.getPlayerIndex());
        engine.witchSave(victim.getPlayerIndex());
        RuleEngine.NightResult result = engine.resolveNight();

        assertEquals(1, result.getDeadPlayers().size());
        assertFalse(victim.isAlive());
    }

    @Test
    public void witchPoisonKillsSeparatelyFromWolfKill() {
        GameEngine engine = freshEngine();
        Player wolfVictim = engine.getPlayerByRole(Role.VILLAGER);
        Player poisonTarget = engine.getPlayerByRole(Role.SEER);

        engine.wolfKill(wolfVictim.getPlayerIndex());
        engine.witchPoison(poisonTarget.getPlayerIndex());
        RuleEngine.NightResult result = engine.resolveNight();

        assertEquals(2, result.getDeadPlayers().size());
        assertEquals("killed", wolfVictim.getDiedReason());
        assertEquals("poisoned", poisonTarget.getDiedReason());
        assertTrue(engine.getState().isWitchPoisonUsed());
    }

    @Test
    public void emptyWolfKillIsPeacefulNight() {
        GameEngine engine = freshEngine();

        RuleEngine.NightResult result = engine.resolveNight();

        assertEquals(0, result.getDeadPlayers().size());
        assertTrue(result.getDeathDescription().contains("平安夜"));
    }

    @Test
    public void witchCannotSaveTwice() {
        GameEngine engine = freshEngine();
        Player victim1 = engine.getPlayerByRole(Role.VILLAGER);
        Player victim2 = engine.getPlayerByRole(Role.SEER);

        engine.wolfKill(victim1.getPlayerIndex());
        assertTrue(engine.witchSave(victim1.getPlayerIndex()));
        engine.resolveNight();

        // 第二晚：解药已用
        engine.getState().setCurrentRound(2);
        engine.wolfKill(victim2.getPlayerIndex());
        assertFalse(engine.witchSave(victim2.getPlayerIndex()));
    }

    @Test(expected = IllegalStateException.class)
    public void witchCannotPoisonAfterSaveSameNight() {
        GameEngine engine = freshEngine();
        Player victim = engine.getPlayerByRole(Role.VILLAGER);

        engine.wolfKill(victim.getPlayerIndex());
        engine.witchSave(victim.getPlayerIndex());
        // 同一晚不能既救又毒
        engine.witchPoison(engine.getPlayerByRole(Role.SEER).getPlayerIndex());
    }

    @Test
    public void witchFirstNightSelfSaveBlockedIn12PlayerBoard() {
        GameEngine engine = freshEngine();
        Player witch = engine.getPlayerByRole(Role.WITCH);
        assertTrue(engine.getState().isWitchSaveAvailableRound1());
        assertEquals(1, engine.getState().getCurrentRound());

        // 12 人局首夜不可自救
        assertFalse(engine.witchSave(witch.getPlayerIndex()));
    }

    @Test(expected = IllegalArgumentException.class)
    public void guardCannotProtectSameTargetConsecutively() {
        GameEngine engine = freshEngine();
        Player victim = engine.getPlayerByRole(Role.VILLAGER);

        engine.guardProtect(victim.getPlayerIndex());
        // 连续守护同一目标被拒绝
        engine.guardProtect(victim.getPlayerIndex());
    }

    @Test
    public void goodWinsWhenAllWolvesDead() {
        GameEngine engine = freshEngine();
        for (Player p : engine.getState().getPlayers()) {
            if (p.getCamp().equals("wolf")) {
                p.setAlive(false);
            }
        }
        RuleEngine ruleEngine = new RuleEngine();
        assertEquals("good", ruleEngine.checkWinner(engine.getState()));
        engine.tryFinalizeGameOver();
        assertTrue(engine.getState().isGameOver());
    }

    @Test
    public void aliveWolvesIncludesWolfKing() {
        GameEngine engine = freshEngine();
        // 杀掉所有小狼，只留狼王
        for (Player p : engine.getState().getPlayers()) {
            if (p.getRole() == Role.WEREWOLF) {
                p.setAlive(false);
            }
        }
        assertEquals(1, engine.getState().getAliveWolves().size());
        assertEquals(Role.WOLF_KING, engine.getState().getAliveWolves().get(0).getRole());
    }
}
