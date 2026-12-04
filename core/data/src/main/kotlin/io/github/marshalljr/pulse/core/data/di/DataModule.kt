package io.github.marshalljr.pulse.core.data.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.marshalljr.pulse.core.datastore.SettingsStore
import io.github.marshalljr.pulse.core.data.RequestBudget
import io.github.marshalljr.pulse.data.garmin.ApiKeyProvider
import io.github.marshalljr.pulse.data.garmin.BearerToken
import io.github.marshalljr.pulse.data.garmin.TokenStore
import io.github.marshalljr.pulse.data.garmin.GarminConfig
import io.github.marshalljr.pulse.data.garmin.GarminPersonalApiClient
import io.github.marshalljr.pulse.data.garmin.PersonalApiTokenProvider
import okhttp3.OkHttpClient
import java.time.Clock
import java.time.Instant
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
    fun tokenProvider(
        http: OkHttpClient,
        config: GarminConfig,
        settings: SettingsStore,
        budget: RequestBudget,
    ): PersonalApiTokenProvider = PersonalApiTokenProvider(
        httpClient = http,
        config = config,
        keyProvider = ApiKeyProvider { settings.apiKey() },
        tokenStore = object : TokenStore {
            override suspend fun load(): BearerToken? =
                settings.accessToken()?.let { (value, expires) -> BearerToken(value, Instant.ofEpochMilli(expires)) }

            override suspend fun save(token: BearerToken?) {
                settings.saveAccessToken(token?.value, token?.expiresAt?.toEpochMilli() ?: 0L)
            }
        },
        gate = budget,
    )

    @Provides
    @Singleton
    fun garminClient(
        http: OkHttpClient,
        config: GarminConfig,
        tokens: PersonalApiTokenProvider,
        budget: RequestBudget,
    ): GarminPersonalApiClient = GarminPersonalApiClient(http, config, tokens, budget)
}
