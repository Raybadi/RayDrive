package com.drdisagree.teledrive.core.telegram

import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val telegramModule = module {
    singleOf(::TdLibTelegramClient)
    single<TelegramClient> { ReadOnlyDrives(get<TdLibTelegramClient>(), get()) }
    single<DriveSharing> { get<TdLibTelegramClient>().sharing }
    singleOf(::TelegramPacer)
}
