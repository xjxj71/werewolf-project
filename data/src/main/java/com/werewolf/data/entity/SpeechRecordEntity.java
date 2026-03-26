package com.werewolf.data.entity;

import androidx.room.*;

@Entity(tableName = "speech_record",
    foreignKeys = @ForeignKey(entity = GameSessionEntity.class,
        parentColumns = "id", childColumns = "gameId", onDelete = ForeignKey.CASCADE))
public class SpeechRecordEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public long gameId;
    public int roundNum;
    public String phase;        // "day_discuss"/"last_words"
    public int speakerId;
    public String content;
    public boolean isAi;
    public String personaId;
    public String llmModel;
    public int llmTokens;
    public long createdAt;
}
