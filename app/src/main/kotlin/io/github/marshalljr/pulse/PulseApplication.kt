package io.github.marshalljr.pulse

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import io.github.marshalljr.pulse.sync.PulseNotifier
import io.github.marshalljr.pulse.sync.PulseWorker
import javax.inject.Inject

@HiltAndroidApp
class PulseApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var notifier: PulseNotifier

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        PulseWorker.schedule(this)
    }
}
