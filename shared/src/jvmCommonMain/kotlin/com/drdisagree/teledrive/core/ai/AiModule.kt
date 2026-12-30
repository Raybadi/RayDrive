package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.core.ai.tools.AppControlTools
import com.drdisagree.teledrive.core.ai.tools.AutomationTools
import com.drdisagree.teledrive.core.ai.tools.FileSelector
import com.drdisagree.teledrive.core.ai.tools.HistoryTools
import com.drdisagree.teledrive.core.ai.tools.IdBook
import com.drdisagree.teledrive.core.ai.tools.LookTools
import com.drdisagree.teledrive.core.ai.tools.MakeTools
import com.drdisagree.teledrive.core.ai.tools.MoreTools
import com.drdisagree.teledrive.core.ai.tools.OrganizeTools
import com.drdisagree.teledrive.core.ai.tools.OwnTools
import com.drdisagree.teledrive.core.ai.tools.PdfWorkTools
import com.drdisagree.teledrive.core.ai.tools.SharedLifeTools
import com.drdisagree.teledrive.core.search.SmartQueryParser
import com.drdisagree.teledrive.domain.repository.FileRepository
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val aiModule = module {
    single { SmartQueryParser() }
    singleOf(::AiAccountStore)
    single<AiClients> { AiClients(::clientFor) }
    singleOf(::IdBook)
    single { AssistantFiles(get<FileRepository>(), get()) }
    // Everything below gets its files through AssistantFiles, never straight from the drive.
    single { FileSelector(get<AssistantFiles>(), get(), get()) }
    single { LookTools(get<AssistantFiles>(), get(), get(), get(), get(), get(), get(), get(), get()) }
    single { OrganizeTools(get<AssistantFiles>(), get(), get(), get(), get(), get(), get(), get(), get()) }
    single { AppControlTools(get<AssistantFiles>(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    single { AutomationTools(get(), get(), get(), get(), get<AssistantFiles>(), get()) }
    singleOf(::PdfWorkTools)
    singleOf(::Transcriber)
    single { MoreTools(get(), get(), get<AssistantFiles>(), get(), get(), get(), get()) }
    single { HistoryTools(get(), get(), get(), get<AssistantFiles>(), get()) }
    single { MakeTools(get(), get(), get(), getOrNull(), get<AssistantFiles>(), get(), get()) }
    single { SharedLifeTools(get(), get(), getOrNull(), getOrNull(), get<AssistantFiles>(), get(), get()) }
    single { OwnTools(get(), { get<AssistantTasks>() }, get()) }
    singleOf(::ChatPhotos)
    singleOf(::ChatStore)
    single {
        AssistantSession(
            accounts = get(),
            clients = get(),
            appTools = get<LookTools>().all() + get<OrganizeTools>().all() +
                    get<AutomationTools>().all() + get<PdfWorkTools>().all() + get<MoreTools>().all() +
                    get<HistoryTools>().all() + get<MakeTools>().all() + get<SharedLifeTools>().all() +
                    get<OwnTools>().all() + get<AppControlTools>().all(),
            ids = get(),
            settings = get(),
            channels = get(),
            store = get(),
            photos = get(),
            memories = get()
        )
    }
    singleOf(::AssistantMemories)
    singleOf(::AssistantHints)
    single { AssistantTasks(get(), get(), run = { title, prompt, chatId -> get<AssistantSession>().runTask(title, prompt, chatId) }) }
}
