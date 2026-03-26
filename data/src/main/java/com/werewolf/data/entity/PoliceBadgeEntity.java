package com.werewolf.data.entity;

import androidx.room.*;

@Entity(tableName = "police_badge_log",
    foreignKeys = @ForeignKey(entity = GameSessionEntity.class,
        parentColumns = "id", childColumns = "gameId", onDelete = ForeignKey.CASCADE))
public class PoliceBadgeEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public long gameId;
    public String eventType;    // "elected"/"transferred"/"destroyed"
    public Integer fromPlayerId;
    public Integer toPlayerId;
    public Integer roundNum;
    public long createdAt;
}
