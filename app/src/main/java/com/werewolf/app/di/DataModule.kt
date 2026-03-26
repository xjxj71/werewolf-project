package com.werewolf.app.di

import android.content.Context
import com.werewolf.data.db.GameDao
import com.werewolf.data.db.WerewolfDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): WerewolfDatabase {
        return WerewolfDatabase.getInstance(context)
    }

    @Provides
    @Singleton
    fun provideGameDao(database: WerewolfDatabase): GameDao {
        return database.gameDao()
    }
}
