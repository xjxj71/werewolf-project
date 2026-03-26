package com.werewolf.data.db;

import androidx.room.*;
import android.content.Context;
import com.werewolf.data.entity.*;

@Database(entities = {
    GameSessionEntity.class, GamePlayerEntity.class,
    NightActionEntity.class, VoteRecordEntity.class,
    SpeechRecordEntity.class, WolfChatEntity.class,
    PoliceBadgeEntity.class, UserConfigEntity.class
}, version = 1)
public abstract class WerewolfDatabase extends RoomDatabase {
    public abstract GameDao gameDao();

    private static volatile WerewolfDatabase INSTANCE;

    public static WerewolfDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (WerewolfDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                        context.getApplicationContext(),
                        WerewolfDatabase.class,
                        "werewolf.db"
                    ).build();
                }
            }
        }
        return INSTANCE;
    }
}
