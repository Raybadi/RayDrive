package com.drdisagree.teledrive.desktop.di

import com.drdisagree.teledrive.core.telegram.DesktopTelegramClient
import com.drdisagree.teledrive.core.automation.TemporaryFiles
import com.drdisagree.teledrive.data.repository.ActivityLog
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.core.lan.WifiShare
import com.drdisagree.teledrive.core.documents.ArchiveUnpacker
import androidx.lifecycle.SavedStateHandle
import com.drdisagree.teledrive.core.ai.AssistantSession
import com.drdisagree.teledrive.data.repository.AppDataBackup
import org.junit.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters
import org.koin.test.verify.verify

class DesktopModulesTest {

    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun everyConstructorDependencyResolves() {
        desktopModule.verify(
            extraTypes = listOf(SavedStateHandle::class),
            injections = injectedParameters(
                // The module collects these itself, so they are not definitions of their own.
                definition<AssistantSession>(List::class),
                definition<AppDataBackup>(Function0::class),
                definition<ArchiveUnpacker>(Long::class),
                definition<WifiShare>(Function0::class),
                definition<FolderLock>(Function0::class),
                definition<ActivityLog>(Function0::class),
                definition<TemporaryFiles>(Function0::class),
                definition<DesktopTelegramClient>(String::class)
            )
        )
    }
}
