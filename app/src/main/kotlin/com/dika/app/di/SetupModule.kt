package com.dika.app.di

import com.dika.app.keypage.AndroidCarLanAddressSource
import com.dika.app.keypage.CarLanAddressSource
import com.dika.app.ui.settings.AndroidVoiceLoopProbe
import com.dika.app.ui.settings.VoiceLoopProbe
import com.dika.app.ui.setup.AndroidMicPermission
import com.dika.app.ui.setup.MicPermission
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SetupModule {

    @Binds
    @Singleton
    abstract fun bindCarLanAddressSource(impl: AndroidCarLanAddressSource): CarLanAddressSource

    @Binds
    @Singleton
    abstract fun bindMicPermission(impl: AndroidMicPermission): MicPermission

    @Binds
    @Singleton
    abstract fun bindVoiceLoopProbe(impl: AndroidVoiceLoopProbe): VoiceLoopProbe
}
