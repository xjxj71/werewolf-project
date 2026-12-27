package com.werewolf.data.db;

import androidx.room.*;
import com.werewolf.data.entity.*;
import java.util.List;

@Dao
public interface GameDao {
    // ========== GameSession CRUD ==========
    @Insert long insertGame(GameSessionEntity game);
    @Update void updateGame(GameSessionEntity game);
    @Query("SELECT * FROM game_session WHERE id = :id") GameSessionEntity getGame(long id);
    @Query("SELECT * FROM game_session WHERE status = 'playing' ORDER BY createdAt DESC")
    List<GameSessionEntity> getPlayingGames();
    // 开新局时把上次没走完的“进行中”记录标成 abandoned，避免结算时被误认成本局
    @Query("UPDATE game_session SET status = 'abandoned' WHERE status = 'playing'")
    void abandonPlayingGames();
    // 清理旧版本观战模式重复结算产生的空记录（没有任何玩家数据的 finished 记录）
    @Query("DELETE FROM game_session WHERE status = 'finished' AND id NOT IN (SELECT DISTINCT gameId FROM game_player)")
    void deleteEmptyFinishedGames();
    @Query("SELECT * FROM game_session WHERE status = 'finished' ORDER BY finishedAt DESC LIMIT :limit")
    List<GameSessionEntity> getFinishedGames(int limit);

    // 全部（兼容旧数据 gameMode 可能为 null）
    @Query("SELECT * FROM game_session WHERE status = 'finished' ORDER BY finishedAt DESC")
    List<GameSessionEntity> getAllFinishedGames();
    @Query("SELECT COUNT(*) FROM game_session WHERE status = 'finished'")
    int getTotalFinishedGames();
    @Query("SELECT COUNT(*) FROM game_session WHERE status = 'finished' AND winnerCamp = :camp")
    int getWinCountByCamp(String camp);
    // 胜场需要按“身份所属阵营 vs 获胜阵营”判定（winnerCamp 存的是 good/wolf，humanRole 存的是角色名，直接相等永远为 0）
    @Query("SELECT humanRole, COUNT(*) as total, SUM(CASE WHEN humanRole != 'SPECTATOR' AND ((winnerCamp = 'good' AND humanRole IN ('SEER','WITCH','HUNTER','GUARD','IDIOT','VILLAGER')) OR (winnerCamp = 'wolf' AND humanRole IN ('WEREWOLF','WOLF_KING'))) THEN 1 ELSE 0 END) as wins FROM game_session WHERE status = 'finished' GROUP BY humanRole")
    List<RoleStats> getStatsByRole();

    // 按模式筛选
    @Query("SELECT * FROM game_session WHERE status = 'finished' AND (gameMode = :mode OR (gameMode IS NULL AND :mode = 'human')) ORDER BY finishedAt DESC")
    List<GameSessionEntity> getFinishedGamesByMode(String mode);
    @Query("SELECT COUNT(*) FROM game_session WHERE status = 'finished' AND (gameMode = :mode OR (gameMode IS NULL AND :mode = 'human'))")
    int getTotalByMode(String mode);
    @Query("SELECT COUNT(*) FROM game_session WHERE status = 'finished' AND winnerCamp = :camp AND (gameMode = :mode OR (gameMode IS NULL AND :mode = 'human'))")
    int getWinCountByCampAndMode(String camp, String mode);
    @Query("SELECT humanRole, COUNT(*) as total, SUM(CASE WHEN humanRole != 'SPECTATOR' AND ((winnerCamp = 'good' AND humanRole IN ('SEER','WITCH','HUNTER','GUARD','IDIOT','VILLAGER')) OR (winnerCamp = 'wolf' AND humanRole IN ('WEREWOLF','WOLF_KING'))) THEN 1 ELSE 0 END) as wins FROM game_session WHERE status = 'finished' AND (gameMode = :mode OR (gameMode IS NULL AND :mode = 'human')) GROUP BY humanRole")
    List<RoleStats> getStatsByRoleAndMode(String mode);

    // ========== GamePlayer ==========
    @Insert void insertPlayers(List<GamePlayerEntity> players);
    @Query("SELECT * FROM game_player WHERE gameId = :gameId ORDER BY playerIndex")
    List<GamePlayerEntity> getPlayers(long gameId);
    @Query("SELECT * FROM game_player WHERE gameId = :gameId AND isAlive = 1")
    List<GamePlayerEntity> getAlivePlayers(long gameId);
    @Update void updatePlayer(GamePlayerEntity player);

    // ========== NightAction ==========
    @Insert long insertNightAction(NightActionEntity action);
    @Query("SELECT COUNT(*) FROM night_action WHERE gameId = :gameId AND roundNum = :roundNum AND actorId = :actorId AND actionType = :actionType")
    int countNightAction(long gameId, int roundNum, int actorId, String actionType);
    @Query("SELECT * FROM night_action WHERE gameId = :gameId ORDER BY roundNum, id")
    List<NightActionEntity> getNightActions(long gameId);

    // ========== VoteRecord ==========
    @Insert long insertVote(VoteRecordEntity vote);
    @Query("SELECT COUNT(*) FROM vote_record WHERE gameId = :gameId AND roundNum = :roundNum AND voteType = :voteType AND voterId = :voterId")
    int countVote(long gameId, int roundNum, String voteType, int voterId);
    @Query("SELECT * FROM vote_record WHERE gameId = :gameId ORDER BY roundNum, id")
    List<VoteRecordEntity> getVotes(long gameId);

    // ========== SpeechRecord ==========
    @Insert long insertSpeech(SpeechRecordEntity speech);
    @Query("SELECT COUNT(*) FROM speech_record WHERE gameId = :gameId AND roundNum = :roundNum AND phase = :phase AND speakerId = :speakerId")
    int countSpeech(long gameId, int roundNum, String phase, int speakerId);
    @Query("SELECT * FROM speech_record WHERE gameId = :gameId ORDER BY roundNum, id")
    List<SpeechRecordEntity> getSpeeches(long gameId);

    // ========== WolfChat ==========
    @Insert long insertWolfChat(WolfChatEntity chat);
    @Query("SELECT * FROM wolf_chat WHERE gameId = :gameId ORDER BY roundNum, id")
    List<WolfChatEntity> getWolfChats(long gameId);

    // ========== PoliceBadge ==========
    @Insert long insertBadgeLog(PoliceBadgeEntity log);
    @Query("SELECT * FROM police_badge_log WHERE gameId = :gameId ORDER BY id")
    List<PoliceBadgeEntity> getBadgeLogs(long gameId);

    // ========== UserConfig ==========
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void saveConfig(UserConfigEntity config);
    @Query("SELECT value FROM user_config WHERE key = :key")
    String getConfig(String key);

    // ========== 按角色统计的 POJO ==========
    class RoleStats {
        public String humanRole;
        public int total;
        public int wins;
    }
}
