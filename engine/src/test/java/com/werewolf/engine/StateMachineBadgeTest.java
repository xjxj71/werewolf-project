package com.werewolf.engine;

import com.werewolf.engine.core.GameStateMachine;
import com.werewolf.engine.model.BoardConfig;
import com.werewolf.engine.model.GameState;
import com.werewolf.engine.model.Player;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * 警长/警徽状态同步 与 阶段状态机测试
 */
public class StateMachineBadgeTest {

    private GameEngine freshEngine() {
        GameEngine engine = new GameEngine();
        engine.newGame(BoardConfig.create12Player(true), 1, null);
        return engine;
    }

    // ========== 警徽 ==========

    @Test
    public void setPoliceChiefSyncsPlayerFlagsAndClearsDestroyed() {
        GameEngine engine = freshEngine();

        engine.setPoliceChief(3);

        GameState state = engine.getState();
        assertEquals(Integer.valueOf(3), state.getPoliceChief());
        assertFalse(state.isPoliceBadgeDestroyed());
        Player chief = state.getPlayers().get(2);
        assertTrue(chief.isPolice());
        assertTrue(chief.isHasPoliceBadge());
    }

    @Test
    public void clearPoliceChiefMarksBadgeDestroyed() {
        GameEngine engine = freshEngine();
        engine.setPoliceChief(3);

        engine.clearPoliceChief();

        GameState state = engine.getState();
        assertNull(state.getPoliceChief());
        assertTrue(state.isPoliceBadgeDestroyed());
        Player oldChief = state.getPlayers().get(2);
        assertFalse(oldChief.isPolice());
        assertFalse(oldChief.isHasPoliceBadge());
    }

    @Test
    public void transferPoliceBadgeMovesFlags() {
        GameEngine engine = freshEngine();
        engine.setPoliceChief(3);
        engine.getState().getPlayers().get(2).setAlive(false);

        engine.transferPoliceBadge(5);

        GameState state = engine.getState();
        assertEquals(Integer.valueOf(5), state.getPoliceChief());
        assertFalse(state.isPoliceBadgeDestroyed());
        assertTrue(state.getPlayers().get(4).isHasPoliceBadge());
        assertFalse(state.getPlayers().get(2).isHasPoliceBadge());
    }

    @Test(expected = IllegalStateException.class)
    public void destroyedPoliceBadgeCannotBeTransferredAgain() {
        GameEngine engine = freshEngine();
        engine.setPoliceChief(3);
        engine.clearPoliceChief();

        engine.transferPoliceBadge(5);
    }

    // ========== 状态机 ==========

    @Test
    public void daySpeechWithWolfExplodedSkipsToNight() {
        GameEngine engine = freshEngine();
        GameState state = engine.getState();
        state.setCurrentPhase(GameState.Phase.DAY_SPEECH);
        state.setWolfExploded(true);
        state.setCurrentRound(2);

        GameStateMachine machine = new GameStateMachine(state);
        GameState.Phase next = machine.nextPhase();

        assertEquals(3, state.getCurrentRound());
        assertTrue(next == GameState.Phase.GUARD_NIGHT || next == GameState.Phase.WOLF_NIGHT);
        assertFalse(state.isWolfExploded());
    }

    @Test
    public void votingTieGoesToPkSpeech() {
        GameEngine engine = freshEngine();
        GameState state = engine.getState();
        state.setCurrentPhase(GameState.Phase.VOTING);

        GameStateMachine machine = new GameStateMachine(state);
        machine.setPkTied(true);

        assertEquals(GameState.Phase.PK_SPEECH, machine.nextPhase());
    }

    @Test
    public void pkVotingResolvedGoesToNightAndIncrementsRound() {
        GameEngine engine = freshEngine();
        GameState state = engine.getState();
        state.setCurrentPhase(GameState.Phase.PK_VOTING);
        state.setCurrentRound(1);

        GameStateMachine machine = new GameStateMachine(state);
        machine.setPkTied(true);

        GameState.Phase next = machine.nextPhase();

        assertEquals(2, state.getCurrentRound());
        assertTrue(next == GameState.Phase.GUARD_NIGHT || next == GameState.Phase.WOLF_NIGHT);
    }

    @Test
    public void daybreakWithDeadPlayersGoesToLastWords() {
        GameEngine engine = freshEngine();
        GameState state = engine.getState();
        state.setCurrentPhase(GameState.Phase.DAYBREAK);
        state.getPlayers().get(1).setAlive(false);
        state.getPlayers().get(1).setDiedRound(1);

        GameStateMachine machine = new GameStateMachine(state);
        assertEquals(GameState.Phase.LAST_WORDS, machine.nextPhase());
    }

    @Test
    public void daybreakWithDeadPlayersOnLaterNightSkipsLastWords() {
        GameEngine engine = freshEngine();
        GameState state = engine.getState();
        state.setCurrentRound(2);
        state.setCurrentPhase(GameState.Phase.DAYBREAK);
        state.getPlayers().get(1).setAlive(false);
        state.getPlayers().get(1).setDiedRound(2);

        GameStateMachine machine = new GameStateMachine(state);
        assertEquals(GameState.Phase.DAY_SPEECH, machine.nextPhase());
    }

    @Test
    public void voteOutEnterLastWordsThenNextNightIncrementsRound() {
        GameEngine engine = freshEngine();
        GameState state = engine.getState();
        state.setCurrentRound(1);
        state.setCurrentPhase(GameState.Phase.VOTING);
        state.getPlayers().get(2).setAlive(false);
        state.getPlayers().get(2).setDiedRound(1);
        state.getPlayers().get(2).setDiedReason("voted");

        engine.enterVoteOutLastWords(3);
        assertEquals(GameState.Phase.LAST_WORDS, state.getCurrentPhase());
        assertTrue(state.isLastWordsAfterVote());
        assertEquals(Integer.valueOf(3), state.getLastWordsPlayerIndex());
        assertFalse(engine.getStateMachine().shouldSkipCurrentPhase());

        GameStateMachine machine = engine.getStateMachine();
        GameState.Phase next = machine.nextPhase();

        assertEquals(2, state.getCurrentRound());
        assertTrue(next == GameState.Phase.GUARD_NIGHT || next == GameState.Phase.WOLF_NIGHT);
        assertFalse(state.isLastWordsAfterVote());
        assertNull(state.getLastWordsPlayerIndex());
    }

    @Test
    public void guardNightSkippedWhenGuardDead() {
        GameEngine engine = freshEngine();
        GameState state = engine.getState();
        Player guard = engine.getPlayerByRole(com.werewolf.engine.model.Role.GUARD);
        guard.setAlive(false);
        state.setCurrentPhase(GameState.Phase.GUARD_NIGHT);

        GameStateMachine machine = new GameStateMachine(state);
        // 守卫死亡后 GUARD_NIGHT 应被跳过（经 WOLF_NIGHT 推进到 SEER_NIGHT）
        assertEquals(GameState.Phase.SEER_NIGHT, machine.skipAndAdvance());
    }
}
