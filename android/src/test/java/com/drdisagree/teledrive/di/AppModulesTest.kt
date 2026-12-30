package com.drdisagree.teledrive.di

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.core.ai.AssistantSession
import com.drdisagree.teledrive.core.ai.AssistantTasks
import com.drdisagree.teledrive.core.ai.tools.OwnTools
import com.drdisagree.teledrive.core.ai.tools.SharedLifeTools
import com.drdisagree.teledrive.core.automation.TemporaryFiles
import com.drdisagree.teledrive.core.documents.ArchiveUnpacker
import com.drdisagree.teledrive.core.lan.WifiShare
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.core.sync.FolderSync
import com.drdisagree.teledrive.data.repository.ActivityLog
import com.drdisagree.teledrive.data.repository.AppDataBackup
import kotlinx.coroutines.CoroutineScope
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
                definition<AppDataBackup>(Function0::class),
                definition<ArchiveUnpacker>(Long::class),
                definition<WifiShare>(Function0::class),
                definition<FolderLock>(Function0::class),
                definition<ActivityLog>(Function0::class),
                definition<TemporaryFiles>(Function0::class),
                // Runs a task through the assistant.
                definition<AssistantTasks>(Function4::class, Function0::class, CoroutineScope::class),
                definition<OwnTools>(Function0::class),
                // Null where the platform has no such thing.
                definition<SharedLifeTools>(FolderSync::class)
            )
        )
    }
}
