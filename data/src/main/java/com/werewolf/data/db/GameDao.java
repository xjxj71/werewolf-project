package com.werewolf.data.db;

import androidx.room.*;
import com.werewolf.data.entity.*;
import java.util.List;

@Dao
public interface GameDao {
    // GameSession CRUD
    @Insert long insertGame(GameSessionEntity game);
    @Update void updateGame(GameSessionEntity game);
    @Query("SELECT * FROM game_session WHERE id = :id") GameSessionEntity getGame(long id);
    @Query("SELECT * FROM game_session WHERE status = 'playing' ORDER BY createdAt DESC")
    List<GameSessionEntity> getPlayingGames();
    @Query("SELECT * FROM game_session WHERE status = 'finished' ORDER BY createdAt DESC LIMIT :limit")
    List<GameSessionEntity> getFinishedGames(int limit);

    // GamePlayer
    @Insert void insertPlayers(List<GamePlayerEntity> players);
    @Query("SELECT * FROM game_player WHERE gameId = :gameId ORDER BY playerIndex")
    List<GamePlayerEntity> getPlayers(long gameId);
    @Query("SELECT * FROM game_player WHERE gameId = :gameId AND isAlive = 1")
    List<GamePlayerEntity> getAlivePlayers(long gameId);
    @Update void updatePlayer(GamePlayerEntity player);

    // NightAction
    @Insert long insertNightAction(NightActionEntity action);
    @Query("SELECT * FROM night_action WHERE gameId = :gameId ORDER BY roundNum, id")
    List<NightActionEntity> getNightActions(long gameId);

    // VoteRecord
    @Insert long insertVote(VoteRecordEntity vote);
    @Query("SELECT * FROM vote_record WHERE gameId = :gameId ORDER BY roundNum, id")
    List<VoteRecordEntity> getVotes(long gameId);

    // SpeechRecord
    @Insert long insertSpeech(SpeechRecordEntity speech);
    @Query("SELECT * FROM speech_record WHERE gameId = :gameId ORDER BY roundNum, id")
    List<SpeechRecordEntity> getSpeeches(long gameId);

    // WolfChat
    @Insert long insertWolfChat(WolfChatEntity chat);
    @Query("SELECT * FROM wolf_chat WHERE gameId = :gameId ORDER BY roundNum, id")
    List<WolfChatEntity> getWolfChats(long gameId);

    // PoliceBadge
    @Insert long insertBadgeLog(PoliceBadgeEntity log);
    @Query("SELECT * FROM police_badge_log WHERE gameId = :gameId ORDER BY id")
    List<PoliceBadgeEntity> getBadgeLogs(long gameId);

    // UserConfig
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void saveConfig(UserConfigEntity config);
    @Query("SELECT value FROM user_config WHERE key = :key")
    String getConfig(String key);
}
