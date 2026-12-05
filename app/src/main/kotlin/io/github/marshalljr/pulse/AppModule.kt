package io.github.marshalljr.pulse

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.marshalljr.pulse.core.data.AppInfo
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun appInfo(): AppInfo = object : AppInfo {
        override val versionName: String = BuildConfig.VERSION_NAME
        override val applicationId: String = BuildConfig.APPLICATION_ID
        override val isDebug: Boolean = BuildConfig.DEBUG
    }
}
