package com.werewolf.engine;

import com.werewolf.engine.core.VoteSystem;
import com.werewolf.engine.model.Player;
import com.werewolf.engine.model.Role;
import com.werewolf.engine.model.VoteRecord;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/**
 * 投票系统测试：多数票 / 平票 / 警长 1.5 票 / 白痴翻牌 / PK 限制
 */
public class VoteSystemTest {

    private final VoteSystem voteSystem = new VoteSystem();

    private Player player(int idx, Role role) {
        return new Player(idx, false, role, null);
    }

    private VoteRecord vote(int voter, Integer target) {
        VoteRecord v = new VoteRecord();
        v.setVoterIndex(voter);
        v.setTargetIndex(target);
        return v;
    }

    @Test
    public void simpleMajorityWins() {
        List<Player> alive = Arrays.asList(player(1, Role.VILLAGER), player(2, Role.VILLAGER),
                player(3, Role.WEREWOLF), player(4, Role.VILLAGER));
        List<VoteRecord> votes = Arrays.asList(vote(1, 3), vote(2, 3), vote(4, 1));

        VoteSystem.VoteResult result = voteSystem.tallyVotes(votes, null, alive);
        assertFalse(result.isTied());
        assertEquals(1, result.getTopCandidates().size());
        assertEquals(3, result.getTopCandidates().get(0).getPlayerIndex());
    }

    @Test
    public void tieIsDetected() {
        List<Player> alive = Arrays.asList(player(1, Role.VILLAGER), player(2, Role.VILLAGER),
                player(3, Role.WEREWOLF), player(4, Role.VILLAGER));
        List<VoteRecord> votes = Arrays.asList(vote(1, 3), vote(2, 4), vote(3, null), vote(4, null));

        VoteSystem.VoteResult result = voteSystem.tallyVotes(votes, null, alive);
        assertTrue(result.isTied());
        assertEquals(2, result.getTopCandidates().size());
    }

    @Test
    public void policeChiefVoteWeightsOnePointFive() {
        Player chief = player(1, Role.VILLAGER);
        Player targetA = player(2, Role.VILLAGER);
        Player targetB = player(3, Role.WEREWOLF);
        List<Player> alive = Arrays.asList(chief, targetA, targetB, player(4, Role.VILLAGER));

        // 警长投 2号（1.5票），普通玩家投 3号（1.0票）→ 2号 出局
        List<VoteRecord> votes = Arrays.asList(vote(1, 2), vote(4, 3));

        VoteSystem.VoteResult result = voteSystem.tallyVotes(votes, chief, alive);
        assertFalse(result.isTied());
        assertEquals(2, result.getTopCandidates().get(0).getPlayerIndex());
        assertEquals(1.5, result.getVoteCount().get(targetA), 0.001);
        assertEquals(1.0, result.getVoteCount().get(targetB), 0.001);
    }

    @Test
    public void idiotRevealedVoteIsSkipped() {
        Player idiot = player(1, Role.IDIOT);
        idiot.setIdiotRevealed(true);
        List<Player> alive = new ArrayList<>(Arrays.asList(idiot,
                player(2, Role.VILLAGER), player(3, Role.WEREWOLF)));

        // 白痴投 3号，普通玩家投 2号 → 白痴的票不计，2号 出局
        List<VoteRecord> votes = Arrays.asList(vote(1, 3), vote(3, 2));

        VoteSystem.VoteResult result = voteSystem.tallyVotes(votes, null, alive);
        assertEquals(1, result.getTopCandidates().size());
        assertEquals(2, result.getTopCandidates().get(0).getPlayerIndex());
    }

    @Test
    public void voteForDeadTargetIsIgnored() {
        Player dead = player(3, Role.WEREWOLF);
        dead.setAlive(false);
        List<Player> alive = Arrays.asList(player(1, Role.VILLAGER), player(2, Role.VILLAGER));

        // 唯一的票投给了已死亡玩家 → 无有效票
        List<VoteRecord> votes = Arrays.asList(vote(1, 3), vote(2, 1));

        VoteSystem.VoteResult result = voteSystem.tallyVotes(votes, null, alive);
        assertEquals(1, result.getTopCandidates().size());
        assertEquals(1, result.getTopCandidates().get(0).getPlayerIndex());
    }

    @Test
    public void abstainVotesAreIgnored() {
        List<Player> alive = Arrays.asList(player(1, Role.VILLAGER), player(2, Role.VILLAGER),
                player(3, Role.WEREWOLF));
        List<VoteRecord> votes = Arrays.asList(vote(1, null), vote(2, null), vote(3, 1));

        VoteSystem.VoteResult result = voteSystem.tallyVotes(votes, null, alive);
        assertEquals(1, result.getTopCandidates().size());
        assertEquals(1, result.getTopCandidates().get(0).getPlayerIndex());
    }

    @Test
    public void pkVotesOnlyCountCandidates() {
        Player candA = player(2, Role.VILLAGER);
        Player candB = player(3, Role.WEREWOLF);
        List<Player> alive = Arrays.asList(player(1, Role.VILLAGER), candA, candB, player(4, Role.VILLAGER));
        List<Player> candidates = Arrays.asList(candA, candB);

        // 有人投了非候选人（1号）→ 该票无效；投 3号 的票有效
        List<VoteRecord> votes = Arrays.asList(vote(1, 3), vote(4, 1));

        VoteSystem.VoteResult result = voteSystem.tallyPKVotes(votes, candidates, null, alive);
        assertEquals(1, result.getTopCandidates().size());
        assertEquals(3, result.getTopCandidates().get(0).getPlayerIndex());
    }

    @Test
    public void pkVoteIdiotRevealedAlsoSkipped() {
        Player idiot = player(1, Role.IDIOT);
        idiot.setIdiotRevealed(true);
        Player candA = player(2, Role.VILLAGER);
        Player candB = player(3, Role.WEREWOLF);
        List<Player> alive = Arrays.asList(idiot, candA, candB, player(4, Role.VILLAGER));

        List<VoteRecord> votes = Arrays.asList(vote(1, 2), vote(4, 3));

        VoteSystem.VoteResult result = voteSystem.tallyPKVotes(votes, Arrays.asList(candA, candB), null, alive);
        assertFalse(result.isTied());
        assertEquals(3, result.getTopCandidates().get(0).getPlayerIndex());
    }
}
