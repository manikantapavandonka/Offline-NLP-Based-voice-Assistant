package com.example.offlinevoiceassistant.di

import com.example.offlinevoiceassistant.audio.*
import com.example.offlinevoiceassistant.stt.*
import com.example.offlinevoiceassistant.translation.*
import com.example.offlinevoiceassistant.tts.*
import com.example.offlinevoiceassistant.pipeline.*
import com.example.offlinevoiceassistant.model.*

import com.example.offlinevoiceassistant.pipeline.TranslationBackend
import com.example.offlinevoiceassistant.pipeline.TranslationBackendImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BackendModule {

    @Binds
    @Singleton
    abstract fun bindTranslationBackend(
        impl: TranslationBackendImpl
    ): TranslationBackend
}




