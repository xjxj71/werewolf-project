package com.werewolf.engine;

import com.werewolf.engine.core.RuleEngine;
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

public class RuleRegressionTest {

    private GameEngine newGame(BoardConfig config, Role humanRole) {
        GameEngine engine = new GameEngine();
        engine.newGame(config, 1, humanRole);
        return engine;
    }

    private VoteRecord vote(int voter, Integer target) {
        VoteRecord vote = new VoteRecord();
        vote.setVoterIndex(voter);
        vote.setTargetIndex(target);
        return vote;
    }

    private Player player(int index, Role role) {
        return new Player(index, false, role, null);
    }

    @Test
    public void nonHunterCannotShoot() {
        GameEngine engine = newGame(BoardConfig.create6Player(), Role.VILLAGER);
        Player villager = engine.getState().getPlayers().get(0);
        villager.setAlive(false);
        villager.setDiedReason("voted");

        assertFalse(engine.canHunterShoot(villager.getPlayerIndex()));
    }

    @Test
    public void nonIdiotCannotReveal() {
        GameEngine engine = newGame(BoardConfig.create6Player(), Role.VILLAGER);
        Player villager = engine.getState().getPlayers().get(0);
        villager.setAlive(false);
        villager.setDiedReason("voted");

        assertFalse(new RuleEngine().canIdiotReveal(engine.getState(), villager.getPlayerIndex()));
    }

    @Test
    public void wolfKingCanTakeAfterNightKillOrShotButNotExplosion() {
        GameEngine nightKill = newGame(BoardConfig.create12Player(true), Role.WOLF_KING);
        Player killedKing = nightKill.getState().getPlayers().get(0);
        killedKing.setAlive(false);
        killedKing.setDiedReason("killed");
        assertTrue(nightKill.canWolfKingTakeSomeone(killedKing.getPlayerIndex()));

        GameEngine shot = newGame(BoardConfig.create12Player(true), Role.WOLF_KING);
        Player shotKing = shot.getState().getPlayers().get(0);
        shotKing.setAlive(false);
        shotKing.setDiedReason("shot");
        assertTrue(shot.canWolfKingTakeSomeone(shotKing.getPlayerIndex()));

        shot.getState().setCurrentPhase(GameState.Phase.DAY_SPEECH);
        shotKing.setAlive(true);
        shotKing.setDiedReason(null);
        assertTrue(shot.wolfExplode(shotKing.getPlayerIndex()));
        assertFalse(shot.canWolfKingTakeSomeone(shotKing.getPlayerIndex()));
    }

    @Test
    public void witchRejectsInvalidSaveWithoutConsumingPotionOrAction() {
        GameEngine engine = newGame(BoardConfig.create6Player(), Role.VILLAGER);
        Player poisonTarget = engine.getState().getAlivePlayers().stream()
                .filter(p -> p.getRole() != Role.WITCH).findFirst().orElseThrow();

        assertFalse(engine.witchSave(0));
        assertFalse(engine.getState().isWitchSaveUsed());
        assertNull(engine.getState().getWitchSaveTarget());

        engine.witchPoison(poisonTarget.getPlayerIndex());
        assertEquals(Integer.valueOf(poisonTarget.getPlayerIndex()), engine.getState().getWitchPoisonTarget());
    }

    @Test
    public void witchCannotSavePlayerWhoWasNotAttacked() {
        GameEngine engine = newGame(BoardConfig.create6Player(), Role.VILLAGER);
        Player victim = engine.getPlayerByRole(Role.VILLAGER);
        Player other = engine.getPlayerByRole(Role.SEER);
        engine.wolfKill(victim.getPlayerIndex());

        assertFalse(engine.witchSave(other.getPlayerIndex()));
        assertFalse(engine.getState().isWitchSaveUsed());
        assertNull(engine.getState().getWitchSaveTarget());
    }

    @Test(expected = IllegalStateException.class)
    public void deadWitchCannotPoison() {
        GameEngine engine = newGame(BoardConfig.create6Player(), Role.VILLAGER);
        Player witch = engine.getPlayerByRole(Role.WITCH);
        Player target = engine.getPlayerByRole(Role.VILLAGER);
        witch.setAlive(false);

        engine.witchPoison(target.getPlayerIndex());
    }

    @Test(expected = IllegalStateException.class)
    public void deadSeerCannotCheck() {
        GameEngine engine = newGame(BoardConfig.create6Player(), Role.VILLAGER);
        Player seer = engine.getPlayerByRole(Role.SEER);
        seer.setAlive(false);

        engine.seerCheck(engine.getPlayerByRole(Role.VILLAGER).getPlayerIndex());
    }

    @Test(expected = IllegalArgumentException.class)
    public void seerCannotCheckDeadTarget() {
        GameEngine engine = newGame(BoardConfig.create6Player(), Role.VILLAGER);
        Player target = engine.getPlayerByRole(Role.VILLAGER);
        target.setAlive(false);

        engine.seerCheck(target.getPlayerIndex());
    }

    @Test(expected = IllegalArgumentException.class)
    public void guardCannotProtectDeadTarget() {
        GameEngine engine = newGame(BoardConfig.create12Player(true), Role.VILLAGER);
        Player target = engine.getPlayerByRole(Role.VILLAGER);
        target.setAlive(false);

        engine.guardProtect(target.getPlayerIndex());
    }

    @Test
    public void secondNightWithoutGuardActionDoesNotReuseOldTarget() {
        GameEngine engine = newGame(BoardConfig.create12Player(true), Role.VILLAGER);
        Player guarded = engine.getPlayerByRole(Role.VILLAGER);
        Player firstVictim = engine.getPlayerByRole(Role.SEER);

        engine.guardProtect(guarded.getPlayerIndex());
        engine.wolfKill(firstVictim.getPlayerIndex());
        engine.resolveNight();

        engine.getState().setCurrentRound(2);
        engine.wolfKill(guarded.getPlayerIndex());
        engine.resolveNight();

        assertFalse(guarded.isAlive());
        assertEquals("killed", guarded.getDiedReason());
    }

    @Test
    public void guardCanProtectSameTargetAgainAfterEmptyNight() {
        GameEngine engine = newGame(BoardConfig.create12Player(true), Role.VILLAGER);
        Player guarded = engine.getPlayerByRole(Role.VILLAGER);

        engine.guardProtect(guarded.getPlayerIndex());
        engine.resolveNight();
        engine.getState().setCurrentRound(2);
        engine.guardProtect(0);
        engine.resolveNight();
        engine.getState().setCurrentRound(3);

        assertTrue(engine.canGuardProtect(guarded.getPlayerIndex()));
    }

    @Test
    public void duplicateDeadAndUnknownVotesAreIgnored() {
        Player first = player(1, Role.VILLAGER);
        Player second = player(2, Role.VILLAGER);
        Player target = player(3, Role.WEREWOLF);
        Player fourth = player(4, Role.VILLAGER);
        List<Player> alive = Arrays.asList(first, second, target, fourth);
        List<VoteRecord> votes = Arrays.asList(
                vote(1, 3), vote(1, 3), vote(99, 3), vote(4, null));

        VoteSystem.VoteResult result = new VoteSystem().tallyVotes(votes, null, alive);

        assertEquals(1.0, result.getVoteCount().get(target), 0.001);
    }

    @Test
    public void deadVoterIsIgnored() {
        Player deadVoter = player(1, Role.VILLAGER);
        deadVoter.setAlive(false);
        Player target = player(3, Role.WEREWOLF);
        List<Player> alive = Arrays.asList(player(2, Role.VILLAGER), target);

        VoteSystem.VoteResult result = new VoteSystem().tallyVotes(
                Arrays.asList(vote(1, 3)), null, alive);

        assertTrue(result.getVoteCount().isEmpty());
        assertTrue(result.getTopCandidates().isEmpty());
    }

    @Test
    public void pkCandidatesCannotVoteInPk() {
        Player voter = player(1, Role.VILLAGER);
        Player candidateA = player(2, Role.VILLAGER);
        Player candidateB = player(3, Role.WEREWOLF);
        Player otherVoter = player(4, Role.VILLAGER);
        List<Player> alive = Arrays.asList(voter, candidateA, candidateB, otherVoter);

        VoteSystem.VoteResult result = new VoteSystem().tallyPKVotes(
                Arrays.asList(vote(2, 3), vote(4, 2)),
                Arrays.asList(candidateA, candidateB), null, alive);

        assertEquals(1.0, result.getVoteCount().get(candidateA), 0.001);
        assertFalse(result.getVoteCount().containsKey(candidateB));
    }

    @Test
    public void resolvedPkAdvanceStopsAtGuardNight() {
        GameEngine engine = newGame(BoardConfig.create12Player(true), Role.VILLAGER);
        engine.getState().setCurrentPhase(GameState.Phase.PK_VOTING);
        engine.getStateMachine().setPkTied(false);

        assertEquals(GameState.Phase.GUARD_NIGHT, engine.advancePhase());
        assertEquals(2, engine.getState().getCurrentRound());
    }

    @Test
    public void finalVoteLastWordsDoesNotStartAnotherNight() {
        GameEngine engine = newGame(BoardConfig.create12Player(true), Role.VILLAGER);
        GameState state = engine.getState();
        state.setWinner("good");
        state.setCurrentPhase(GameState.Phase.LAST_WORDS);
        state.setLastWordsAfterVote(true);
        state.setLastWordsPlayerIndex(3);

        assertEquals(GameState.Phase.GAME_OVER, engine.getStateMachine().nextPhase());
        assertEquals(1, state.getCurrentRound());
    }

    @Test
    public void lastGodHunterShootsBeforeWinnerIsFinalized() {
        GameEngine engine = newGame(BoardConfig.create12Player(true), Role.VILLAGER);
        Player hunter = engine.getPlayerByRole(Role.HUNTER);
        Player lastWolf = engine.getPlayerByRole(Role.WOLF_KING);

        for (Player player : engine.getState().getPlayers()) {
            if (player.getRole().isGod() && player.getRole() != Role.HUNTER) {
                player.setAlive(false);
            }
            if ((player.getRole() == Role.WEREWOLF)) {
                player.setAlive(false);
            }
        }

        engine.wolfKill(hunter.getPlayerIndex());
        engine.resolveNight();

        assertFalse(engine.getState().isGameOver());
        engine.hunterShoot(hunter.getPlayerIndex(), lastWolf.getPlayerIndex());
        engine.tryFinalizeGameOver();

        assertTrue(engine.getState().isGameOver());
        assertEquals("good", engine.getState().getWinner());
        assertEquals(GameState.Phase.GAME_OVER, engine.getState().getCurrentPhase());
    }

    @Test
    public void wolfExplosionDoesNotClearGuardHistory() {
        GameEngine engine = newGame(BoardConfig.create12Player(true), Role.WEREWOLF);
        Player guarded = engine.getPlayerByRole(Role.VILLAGER);
        engine.guardProtect(guarded.getPlayerIndex());
        engine.resolveNight();
        engine.getState().setCurrentPhase(GameState.Phase.DAY_SPEECH);

        assertTrue(engine.wolfExplode(1));

        assertEquals(Integer.valueOf(guarded.getPlayerIndex()), engine.getState().getGuardLastTarget());
        assertFalse(engine.canGuardProtect(guarded.getPlayerIndex()));
    }

    @Test(expected = IllegalArgumentException.class)
    public void invalidHumanSeatIsRejected() {
        GameEngine engine = new GameEngine();
        engine.newGame(BoardConfig.create6Player(), -1, null);
    }
}
