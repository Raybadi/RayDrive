package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.core.ai.tools.AppControlTools
import com.drdisagree.teledrive.core.ai.tools.AutomationTools
import com.drdisagree.teledrive.core.ai.tools.FileSelector
import com.drdisagree.teledrive.core.ai.tools.IdBook
import com.drdisagree.teledrive.core.ai.tools.LookTools
import com.drdisagree.teledrive.core.ai.tools.MoreTools
import com.drdisagree.teledrive.core.ai.tools.OrganizeTools
import com.drdisagree.teledrive.core.ai.tools.PdfWorkTools
import com.drdisagree.teledrive.core.search.SmartQueryParser
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val aiModule = module {
    single { SmartQueryParser() }
    singleOf(::AiAccountStore)
    single<AiClients> { AiClients(::clientFor) }
    singleOf(::IdBook)
    singleOf(::FileSelector)
    singleOf(::LookTools)
    singleOf(::OrganizeTools)
    singleOf(::AppControlTools)
    singleOf(::AutomationTools)
    singleOf(::PdfWorkTools)
    singleOf(::Transcriber)
    singleOf(::MoreTools)
    singleOf(::ChatPhotos)
    singleOf(::ChatStore)
    single {
        AssistantSession(
            accounts = get(),
            clients = get(),
            appTools = get<LookTools>().all() + get<OrganizeTools>().all() +
                    get<AutomationTools>().all() + get<PdfWorkTools>().all() + get<MoreTools>().all() + get<AppControlTools>().all(),
            ids = get(),
            settings = get(),
            channels = get(),
            store = get(),
            photos = get()
        )
    }
}
