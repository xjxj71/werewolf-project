package com.werewolf.data.entity;

import androidx.room.*;

@Entity(tableName = "vote_record",
    foreignKeys = @ForeignKey(entity = GameSessionEntity.class,
        parentColumns = "id", childColumns = "gameId", onDelete = ForeignKey.CASCADE))
public class VoteRecordEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public long gameId;
    public int roundNum;
    public String voteType;     // "normal"/"pk"/"police_election"
    public int voterId;
    public Integer targetId;    // null = 弃权
    public boolean isPoliceVote;
    public long createdAt;
}
