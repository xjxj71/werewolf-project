package com.werewolf.data.db;

import androidx.room.*;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import android.content.Context;
import com.werewolf.data.entity.*;

@Database(entities = {
    GameSessionEntity.class, GamePlayerEntity.class,
    NightActionEntity.class, VoteRecordEntity.class,
    SpeechRecordEntity.class, WolfChatEntity.class,
    PoliceBadgeEntity.class, UserConfigEntity.class
}, version = 2)
public abstract class WerewolfDatabase extends RoomDatabase {
    public abstract GameDao gameDao();

    private static volatile WerewolfDatabase INSTANCE;

    /** version 1 → 2: 新增 gameMode 列 */
    private static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE game_session ADD COLUMN gameMode TEXT DEFAULT 'human'");
        }
    };

    public static WerewolfDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (WerewolfDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                        context.getApplicationContext(),
                        WerewolfDatabase.class,
                        "werewolf.db"
                    ).addMigrations(MIGRATION_1_2).build();
                }
            }
        }
        return INSTANCE;
    }
}
