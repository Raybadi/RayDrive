package com.drdisagree.teledrive.desktop.di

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
                definition<AppDataBackup>(Function0::class)
            )
        )
    }
}
