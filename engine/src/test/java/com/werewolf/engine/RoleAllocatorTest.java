package com.werewolf.engine;

import com.werewolf.engine.core.RoleAllocator;
import com.werewolf.engine.model.BoardConfig;
import com.werewolf.engine.model.GameState;
import com.werewolf.engine.model.Player;
import com.werewolf.engine.model.Role;
import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

/**
 * 角色分配测试
 */
public class RoleAllocatorTest {

    private final RoleAllocator allocator = new RoleAllocator();

    @Test
    public void allocate6PlayerBoardHasCorrectRoles() {
        List<Role> roles = allocator.allocate(BoardConfig.create6Player());
        assertEquals(6, roles.size());
        Map<Role, Long> count = roles.stream().collect(Collectors.groupingBy(r -> r, Collectors.counting()));
        assertEquals(Long.valueOf(2), count.get(Role.WEREWOLF));
        assertEquals(Long.valueOf(1), count.get(Role.SEER));
        assertEquals(Long.valueOf(1), count.get(Role.WITCH));
        assertEquals(Long.valueOf(2), count.get(Role.VILLAGER));
    }

    @Test
    public void guard12PlayerBoardContainsWolfKing() {
        List<Role> roles = allocator.allocate(BoardConfig.create12Player(true));
        assertEquals(12, roles.size());
        assertEquals(1, roles.stream().filter(r -> r == Role.WOLF_KING).count());
        assertEquals(3, roles.stream().filter(r -> r == Role.WEREWOLF).count());
        assertEquals(1, roles.stream().filter(r -> r == Role.GUARD).count());
    }

    @Test
    public void noGuard12PlayerBoardHasFourSmallWolvesOnly() {
        List<Role> roles = allocator.allocate(BoardConfig.create12Player(false));
        assertEquals(12, roles.size());
        assertEquals(0, roles.stream().filter(r -> r == Role.WOLF_KING).count());
        assertEquals(4, roles.stream().filter(r -> r == Role.WEREWOLF).count());
        assertEquals(1, roles.stream().filter(r -> r == Role.IDIOT).count());
    }

    @Test
    public void fixedRolePlacedAtIndex0() {
        List<Role> roles = allocator.allocateWithFixedRole(BoardConfig.create12Player(true), Role.WOLF_KING);
        assertEquals(Role.WOLF_KING, roles.get(0));
        assertEquals(12, roles.size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void fixedRoleThrowsWhenRoleNotInBoard() {
        // 6 人板没有猎人
        allocator.allocateWithFixedRole(BoardConfig.create6Player(), Role.HUNTER);
    }

    @Test(expected = IllegalArgumentException.class)
    public void fixedRoleThrowsOnNullRole() {
        allocator.allocateWithFixedRole(BoardConfig.create6Player(), null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void fixedRoleThrowsOnNullConfig() {
        allocator.allocateWithFixedRole(null, Role.WEREWOLF);
    }

    @Test
    public void newGamePutsHumanRoleAtChosenSeat() {
        GameEngine engine = new GameEngine();
        GameState state = engine.newGame(BoardConfig.create12Player(true), 5, Role.SEER);

        Player seat5 = state.getPlayers().get(4);
        assertTrue(seat5.isHuman());
        assertEquals(Role.SEER, seat5.getRole());
        assertEquals("good", seat5.getCamp());

        Player seat1 = state.getPlayers().get(0);
        assertFalse(seat1.isHuman());
        assertNotEquals(Role.SEER, seat1.getRole());
    }

    @Test
    public void newGameWithoutFixedRoleHasSingleHuman() {
        GameEngine engine = new GameEngine();
        GameState state = engine.newGame(BoardConfig.create6Player(), 1, null);
        long humans = state.getPlayers().stream().filter(Player::isHuman).count();
        assertEquals(1, humans);
    }
}
