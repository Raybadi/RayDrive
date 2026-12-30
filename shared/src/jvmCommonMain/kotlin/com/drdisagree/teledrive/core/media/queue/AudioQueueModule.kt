package com.drdisagree.teledrive.core.media.queue

import org.koin.dsl.module

/** Each platform adds its [AudioEngine]. */
val audioQueueModule = module {
    single { SleepTimer() }
    single { AudioQueue(get(), get()) }
}
