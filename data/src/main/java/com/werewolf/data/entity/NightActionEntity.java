package com.werewolf.data.entity;

import androidx.room.*;

@Entity(tableName = "night_action",
    foreignKeys = @ForeignKey(entity = GameSessionEntity.class,
        parentColumns = "id", childColumns = "gameId", onDelete = ForeignKey.CASCADE))
public class NightActionEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public long gameId;
    public int roundNum;
    public int actorId;
    public String actionType;   // "kill"/"guard"/"check"/"save"/"poison"/"skip"
    public Integer targetId;
    public String result;
    public boolean isValid;
    public String reason;
    public long createdAt;
}
