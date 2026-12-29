package com.drdisagree.teledrive.di

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.drdisagree.teledrive.core.ai.AssistantSession
import com.drdisagree.teledrive.data.repository.AppDataBackup
import androidx.work.WorkerParameters
import org.junit.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.module
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters
import org.koin.test.verify.verify

class AppModulesTest {

    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun everyConstructorDependencyResolves() {
        module { includes(appModules) }.verify(
            extraTypes = listOf(
                Context::class,
                WorkerParameters::class,
                SavedStateHandle::class
            ),
            injections = injectedParameters(
                // The module collects these itself, so they are not definitions of their own.
                definition<AssistantSession>(List::class),
                definition<AppDataBackup>(Function0::class)
            )
        )
    }
}
