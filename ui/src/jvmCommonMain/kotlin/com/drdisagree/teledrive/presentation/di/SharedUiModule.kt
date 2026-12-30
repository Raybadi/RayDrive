package com.drdisagree.teledrive.presentation.di

import com.drdisagree.teledrive.core.media.CollageMaker
import com.drdisagree.teledrive.presentation.AppViewModel
import com.drdisagree.teledrive.presentation.activity.ActivityViewModel
import com.drdisagree.teledrive.presentation.analysis.StorageAnalysisViewModel
import com.drdisagree.teledrive.presentation.applock.FolderPinViewModel
import com.drdisagree.teledrive.presentation.assistant.AiSetupViewModel
import com.drdisagree.teledrive.presentation.assistant.AssistantViewModel
import com.drdisagree.teledrive.presentation.assistant.TasksViewModel
import com.drdisagree.teledrive.presentation.automation.AutomationViewModel
import com.drdisagree.teledrive.presentation.automation.BackupCheckViewModel
import com.drdisagree.teledrive.presentation.channels.ChannelsViewModel
import com.drdisagree.teledrive.presentation.channels.DrivePeopleViewModel
import com.drdisagree.teledrive.presentation.channels.JoinDriveViewModel
import com.drdisagree.teledrive.presentation.cleanup.PhotoCleanupViewModel
import com.drdisagree.teledrive.presentation.cloud.CloudAccountsViewModel
import com.drdisagree.teledrive.presentation.cloud.CloudBrowserViewModel
import com.drdisagree.teledrive.presentation.collection.CollectionViewModel
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.files.FileClipboard
import com.drdisagree.teledrive.presentation.files.FilesViewModel
import com.drdisagree.teledrive.presentation.gallery.GalleryViewModel
import com.drdisagree.teledrive.presentation.home.HomeViewModel
import com.drdisagree.teledrive.presentation.map.PhotoMapViewModel
import com.drdisagree.teledrive.presentation.note.NoteEditorViewModel
import com.drdisagree.teledrive.presentation.onboarding.OnboardingViewModel
import com.drdisagree.teledrive.presentation.people.PeopleViewModel
import com.drdisagree.teledrive.presentation.people.PersonViewModel
import com.drdisagree.teledrive.presentation.photoedit.DrawnCollage
import com.drdisagree.teledrive.presentation.photoedit.PhotoEditorViewModel
import com.drdisagree.teledrive.presentation.playlist.PlaylistViewModel
import com.drdisagree.teledrive.presentation.playlist.PlaylistsViewModel
import com.drdisagree.teledrive.presentation.preview.PreviewContentResolver
import com.drdisagree.teledrive.presentation.preview.PreviewLists
import com.drdisagree.teledrive.presentation.preview.PreviewViewModel
import com.drdisagree.teledrive.presentation.proxy.ProxyViewModel
import com.drdisagree.teledrive.presentation.report.MonthlyReportViewModel
import com.drdisagree.teledrive.presentation.search.SearchViewModel
import com.drdisagree.teledrive.presentation.settings.AppDataViewModel
import com.drdisagree.teledrive.presentation.settings.ExclusionsViewModel
import com.drdisagree.teledrive.presentation.settings.SettingsViewModel
import com.drdisagree.teledrive.presentation.sign.MarkPdfViewModel
import com.drdisagree.teledrive.presentation.sign.SignPdfViewModel
import com.drdisagree.teledrive.presentation.slideshow.SlideshowViewModel
import com.drdisagree.teledrive.presentation.tools.CollageViewModel
import com.drdisagree.teledrive.presentation.tools.CommentsViewModel
import com.drdisagree.teledrive.presentation.tools.CutVideoViewModel
import com.drdisagree.teledrive.presentation.tools.DriveCopyViewModel
import com.drdisagree.teledrive.presentation.tools.FileToolsViewModel
import com.drdisagree.teledrive.presentation.tools.LinksViewModel
import com.drdisagree.teledrive.presentation.tools.PaperViewModel
import com.drdisagree.teledrive.presentation.tools.RecorderViewModel
import com.drdisagree.teledrive.presentation.tools.ScanViewModel
import com.drdisagree.teledrive.presentation.tools.TemporaryViewModel
import com.drdisagree.teledrive.presentation.tools.UnpackViewModel
import com.drdisagree.teledrive.presentation.tools.WifiShareViewModel
import com.drdisagree.teledrive.presentation.transfers.TransfersViewModel
import com.drdisagree.teledrive.presentation.trash.TrashViewModel
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val sharedUiModule = module {
    singleOf(::PreviewContentResolver)
    singleOf(::FileClipboard)
    single { UserNotices() }
    single { PreviewLists() }
    single<CollageMaker> { DrawnCollage(get(), get(), get()) }
    viewModelOf(::AppViewModel)
    viewModelOf(::PreviewViewModel)
    viewModelOf(::ChannelsViewModel)
    viewModelOf(::DrivePeopleViewModel)
    viewModelOf(::JoinDriveViewModel)
    viewModelOf(::DriveCopyViewModel)
    viewModelOf(::WifiShareViewModel)
    viewModelOf(::RecorderViewModel)
    viewModelOf(::PaperViewModel)
    viewModelOf(::UnpackViewModel)
    viewModelOf(::SignPdfViewModel)
    viewModelOf(::FolderPinViewModel)
    viewModelOf(::ActivityViewModel)
    viewModelOf(::TasksViewModel)
    viewModelOf(::MarkPdfViewModel)
    viewModelOf(::PersonViewModel)
    viewModelOf(::PeopleViewModel)
    viewModelOf(::CutVideoViewModel)
    viewModelOf(::CollageViewModel)
    viewModelOf(::SlideshowViewModel)
    viewModelOf(::CommentsViewModel)
    viewModelOf(::TemporaryViewModel)
    viewModelOf(::CollectionViewModel)
    viewModelOf(::FilesViewModel)
    viewModelOf(::GalleryViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::OnboardingViewModel)
    viewModelOf(::NoteEditorViewModel)
    viewModelOf(::ProxyViewModel)
    viewModelOf(::SearchViewModel)
    viewModelOf(::FileToolsViewModel)
    viewModelOf(::PlaylistsViewModel)
    viewModelOf(::PlaylistViewModel)
    viewModelOf(::AssistantViewModel)
    viewModelOf(::AiSetupViewModel)
    viewModelOf(::AutomationViewModel)
    viewModelOf(::BackupCheckViewModel)
    viewModelOf(::PhotoMapViewModel)
    viewModelOf(::PhotoCleanupViewModel)
    viewModelOf(::MonthlyReportViewModel)
    viewModelOf(::LinksViewModel)
    viewModelOf(::ScanViewModel)
    viewModelOf(::AppDataViewModel)
    viewModelOf(::PhotoEditorViewModel)
    viewModelOf(::SettingsViewModel)
    viewModelOf(::ExclusionsViewModel)
    viewModelOf(::TransfersViewModel)
    viewModelOf(::TrashViewModel)
    viewModelOf(::StorageAnalysisViewModel)
    viewModelOf(::CloudAccountsViewModel)
    viewModelOf(::CloudBrowserViewModel)
}
