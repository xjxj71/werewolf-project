package com.werewolf.data.entity;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "game_session")
public class GameSessionEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public String boardType;      // "6" / "9" / "10" / "12"
    public String boardConfig;    // JSON
    public int humanPlayerId;
    public String humanRole;
    public String gameMode;       // "human" / "spectator"
    public String status;         // "playing" / "finished"
    public String winnerCamp;     // "good" / "wolf" / null
    public int roundsPlayed;
    public long durationMs;
    public long createdAt;
    public Long finishedAt;
}
