package com.example.offlinevoiceassistant.di

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import android.content.Context
import com.example.offlinevoiceassistant.data.AppDatabase
import com.example.offlinevoiceassistant.data.EntryDao
import com.example.offlinevoiceassistant.data.SessionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.get(context)
    }

    @Provides
    fun provideSessionDao(database: AppDatabase): SessionDao = database.sessionDao()

    @Provides
    fun provideEntryDao(database: AppDatabase): EntryDao = database.entryDao()

    @Provides
    @Singleton
    fun provideRollingAudioBuffer(): RollingAudioBuffer {
        return RollingAudioBuffer(windowSize = 480000) // 30 seconds window for 16kHz audio (Max Whisper context)
    }
}
