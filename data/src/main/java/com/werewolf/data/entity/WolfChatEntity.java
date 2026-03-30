package com.werewolf.data.entity;

import androidx.room.*;

@Entity(tableName = "wolf_chat",
    foreignKeys = @ForeignKey(entity = GameSessionEntity.class,
        parentColumns = "id", childColumns = "gameId", onDelete = ForeignKey.CASCADE))
public class WolfChatEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public long gameId;
    public int roundNum;
    public int speakerId;
    public String content;
    public boolean isAi;
    public long createdAt;
}
