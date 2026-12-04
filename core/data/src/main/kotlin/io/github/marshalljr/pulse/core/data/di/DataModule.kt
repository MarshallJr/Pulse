package io.github.marshalljr.pulse.core.data.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.marshalljr.pulse.core.datastore.SettingsStore
import io.github.marshalljr.pulse.data.garmin.ApiKeyProvider
import io.github.marshalljr.pulse.data.garmin.GarminConfig
import io.github.marshalljr.pulse.data.garmin.GarminPersonalApiClient
import io.github.marshalljr.pulse.data.garmin.PersonalApiTokenProvider
import okhttp3.OkHttpClient
import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun clock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    fun okHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun garminConfig(): GarminConfig = GarminConfig()

    @Provides
    @Singleton
    fun tokenProvider(http: OkHttpClient, config: GarminConfig, settings: SettingsStore): PersonalApiTokenProvider =
        PersonalApiTokenProvider(http, config, ApiKeyProvider { settings.apiKey() })

    @Provides
    @Singleton
    fun garminClient(http: OkHttpClient, config: GarminConfig, tokens: PersonalApiTokenProvider): GarminPersonalApiClient =
        GarminPersonalApiClient(http, config, tokens)
}
