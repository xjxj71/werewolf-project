package com.werewolf.data.entity;

import androidx.room.*;

@Entity(tableName = "game_player",
    foreignKeys = @ForeignKey(entity = GameSessionEntity.class,
        parentColumns = "id", childColumns = "gameId", onDelete = ForeignKey.CASCADE))
public class GamePlayerEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public long gameId;
    public int playerIndex;
    public boolean isHuman;
    public String role;
    public String camp;
    public String personaId;
    public boolean isAlive;
    public Integer diedRound;
    public String diedReason;
}
