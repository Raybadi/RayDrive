package com.drdisagree.teledrive.presentation.navigation

import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.toRoute
import com.drdisagree.teledrive.presentation.activity.ActivityScreen
import com.drdisagree.teledrive.presentation.analysis.StorageAnalysisScreen
import com.drdisagree.teledrive.presentation.assistant.AssistantScreen
import com.drdisagree.teledrive.presentation.assistant.TasksScreen
import com.drdisagree.teledrive.presentation.automation.BackupCheckScreen
import com.drdisagree.teledrive.presentation.automation.RemindersScreen
import com.drdisagree.teledrive.presentation.automation.RulesScreen
import com.drdisagree.teledrive.presentation.channels.ChannelsScreen
import com.drdisagree.teledrive.presentation.cleanup.PhotoCleanupScreen
import com.drdisagree.teledrive.presentation.cloud.CloudBrowserScreen
import com.drdisagree.teledrive.presentation.collection.CollectionScreen
import com.drdisagree.teledrive.presentation.files.FilesScreen
import com.drdisagree.teledrive.presentation.gallery.GalleryScreen
import com.drdisagree.teledrive.presentation.home.HomeScreen
import com.drdisagree.teledrive.presentation.map.PhotoMapScreen
import com.drdisagree.teledrive.presentation.navigateTopLevel
import com.drdisagree.teledrive.presentation.navigation.NavigationTransitions.isPeerSwitch
import com.drdisagree.teledrive.presentation.navigation.NavigationTransitions.movesForward
import com.drdisagree.teledrive.presentation.navigation.components.UnderBottomBar
import com.drdisagree.teledrive.presentation.note.NoteEditorScreen
import com.drdisagree.teledrive.presentation.onboarding.OnboardingScreen
import com.drdisagree.teledrive.presentation.people.PeopleScreen
import com.drdisagree.teledrive.presentation.people.PersonScreen
import com.drdisagree.teledrive.presentation.photoedit.PhotoEditorScreen
import com.drdisagree.teledrive.presentation.platform.LocalPlatformScreens
import com.drdisagree.teledrive.presentation.playlist.PlaylistScreen
import com.drdisagree.teledrive.presentation.playlist.PlaylistsScreen
import com.drdisagree.teledrive.presentation.proxy.ProxyScreen
import com.drdisagree.teledrive.presentation.report.MonthlyReportScreen
import com.drdisagree.teledrive.presentation.search.SearchScreen
import com.drdisagree.teledrive.presentation.settings.ExclusionsScreen
import com.drdisagree.teledrive.presentation.settings.SettingsScreen
import com.drdisagree.teledrive.presentation.settings.SettingsSectionScreen
import com.drdisagree.teledrive.presentation.settings.SettingsSectionType
import com.drdisagree.teledrive.presentation.sign.MarkPdfScreen
import com.drdisagree.teledrive.presentation.sign.SignPdfScreen
import com.drdisagree.teledrive.presentation.slideshow.SlideshowScreen
import com.drdisagree.teledrive.presentation.sync.FolderSyncScreen
import com.drdisagree.teledrive.presentation.transfers.TransfersScreen
import com.drdisagree.teledrive.presentation.trash.TrashScreen
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.album_not_in_folder
import com.drdisagree.teledrive.resources.collection_favorites_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun AppNavHost(
    navController: NavHostController,
    startDestination: Route,
    tabSwitch: TabSwitch,
    modifier: Modifier = Modifier,
    verticalTabMotion: Boolean = false
) {
    val currentEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(currentEntry) { tabSwitch.end() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = {
            val tab = tabSwitch.forward
            when {
                tab != null -> tabEnterFor(verticalTabMotion, tab, rtl)
                isPeerSwitch() -> tabEnterFor(verticalTabMotion, movesForward(), rtl)
                else -> NavigationTransitions.sharedAxisEnter(forward = true, rtl = rtl)
            }
        },
        exitTransition = {
            val tab = tabSwitch.forward
            when {
                tab != null -> tabExitFor(verticalTabMotion, tab, rtl)
                isPeerSwitch() -> tabExitFor(verticalTabMotion, movesForward(), rtl)
                else -> NavigationTransitions.sharedAxisExit(forward = true, rtl = rtl)
            }
        },
        popEnterTransition = {
            val tab = tabSwitch.forward
            when {
                tab != null -> tabEnterFor(verticalTabMotion, tab, rtl)
                isPeerSwitch() -> tabEnterFor(verticalTabMotion, movesForward(), rtl)
                else -> NavigationTransitions.sharedAxisEnter(forward = false, rtl = rtl)
            }
        },
        popExitTransition = {
            val tab = tabSwitch.forward
            when {
                tab != null -> tabExitFor(verticalTabMotion, tab, rtl)
                isPeerSwitch() -> tabExitFor(verticalTabMotion, movesForward(), rtl)
                else -> NavigationTransitions.sharedAxisExit(forward = false, rtl = rtl)
            }
        }
    ) {
        composable<Route.Onboarding> {
            OnboardingScreen(
                onOpenProxy = { navController.navigateOnce(Route.Proxy) },
                onFinished = {
                    navController.navigateOnce(Route.Home) {
                        popUpTo(Route.Onboarding) { inclusive = true }
                    }
                }
            )
        }
        composable<Route.Home> {
            UnderBottomBar {
                HomeScreen(
                    onOpenFile = { id, sequence ->
                        navController.navigateOnce(sequence.routeFor(id))
                    },
                    onOpenFolder = { navController.navigateOnce(Route.Files(it)) },
                    onOpenTransfers = { navController.navigateOnce(Route.Transfers) },
                    onOpenTrash = { navController.navigateOnce(Route.Trash) },
                    onOpenChannels = { navController.navigateOnce(Route.Channels) },
                    onOpenCollection = { navController.navigateOnce(Route.Collection(it.name)) },
                    onOpenAllFiles = {
                        navigateTopLevel(
                            navController,
                            tabSwitch,
                            TopLevelDestination.HOME.ordinal,
                            TopLevelDestination.FILES
                        )
                    },
                    onOpenCategory = { navController.navigateOnce(Route.Search(it.name)) },
                    onOpenBackupSettings = {
                        navController.navigateOnce(
                            Route.SettingsSection(SettingsSectionType.BACKUP.name)
                        )
                    },
                    onOpenSecuritySettings = {
                        navController.navigateOnce(
                            Route.SettingsSection(SettingsSectionType.SECURITY.name)
                        )
                    },
                    onOpenStorageAnalysis = { navController.navigateOnce(Route.StorageAnalysis) },
                    onOpenCloud = {
                        navController.navigateOnce(
                            Route.SettingsSection(SettingsSectionType.CLOUD.name)
                        )
                    },
                    onOpenPlaylists = { navController.navigateOnce(Route.Playlists) },
                    onOpenSearch = { navController.navigateOnce(Route.Search()) },
                    onOpenSmartFolder = { folder ->
                        navController.navigateOnce(
                            Route.Search(category = folder.category?.name, text = folder.query, tag = folder.tag)
                        )
                    },
                    onOpenReminders = { navController.navigateOnce(Route.Reminders) },
                    onOpenReport = { navController.navigateOnce(Route.MonthlyReport) },
                    onOpenAssistant = { navController.navigateOnce(Route.Assistant()) }
                )
            }
        }
        composable<Route.Files> { entry ->
            UnderBottomBar {
                val filesRoute = entry.toRoute<Route.Files>()
                val isRoot = filesRoute.folderId == null
                FilesScreen(
                    focusFileId = filesRoute.focusFileId,
                    onOpenFolder = { navController.navigateOnce(Route.Files(it)) },
                    onOpenCrumb = { folderId ->
                        val route = Route.Files(folderId)
                        if (!navController.popBackStack(route, inclusive = false)) {
                            navController.navigateOnce(route)
                        }
                    },
                    onOpenFile = { id, sequence ->
                        navController.navigateOnce(sequence.routeFor(id))
                    },
                    onOpenSearch = { folderId -> navController.navigateOnce(Route.Search(folderId = folderId)) },
                    onNewNote = { folderId ->
                        navController.navigateOnce(Route.NoteEditor(folderId = folderId))
                    },
                    onEditNote = { fileId, title ->
                        navController.navigateOnce(
                            Route.NoteEditor(fileId = fileId, title = title)
                        )
                    },
                    onBack = if (isRoot) null else ({ navController.popBackStackOnce() }),
                    onReplaceFolder = { survivorId ->
                        navController.navigate(Route.Files(survivorId)) {
                            popUpTo(filesRoute) { inclusive = true }
                        }
                    }
                )
            }
        }
        composable<Route.Gallery> {
            UnderBottomBar {
                val unfiledAlbumName = stringResource(Res.string.album_not_in_folder)
                val favoritesAlbumName = stringResource(Res.string.collection_favorites_title)
                GalleryScreen(
                    onOpenFile = { id, sequence ->
                        navController.navigateOnce(sequence.routeFor(id))
                    },
                    onOpenAlbum = { album ->
                        navController.navigateOnce(
                            Route.GalleryAlbum(
                                folderId = album.folderId,
                                title = if (album.favorites) favoritesAlbumName else album.name ?: unfiledAlbumName,
                                favorites = album.favorites
                            )
                        )
                    },
                    onOpenFolder = { folderId, fileId ->
                        navController.navigateOnce(Route.Files(folderId, fileId))
                    }
                )
            }
        }
        composable<Route.GalleryAlbum> {
            UnderBottomBar {
                GalleryScreen(
                    onOpenFile = { id, sequence ->
                        navController.navigateOnce(sequence.routeFor(id))
                    },
                    onOpenFolder = { folderId, fileId ->
                        navController.navigateOnce(Route.Files(folderId, fileId))
                    },
                    onBack = { navController.popBackStackOnce() }
                )
            }
        }
        composable<Route.Preview>(
            enterTransition = { NavigationTransitions.previewEnter() },
            exitTransition = { NavigationTransitions.fadeThroughExit() },
            popEnterTransition = { NavigationTransitions.fadeThroughEnter() },
            popExitTransition = { NavigationTransitions.previewExit() }
        ) {
            LocalPlatformScreens.current.Preview(
                onBack = { navController.popBackStackOnce() },
                onEditNote = { fileId, title ->
                    navController.navigateOnce(
                        Route.NoteEditor(fileId = fileId, title = title)
                    )
                }
            )
        }
        composable<Route.Transfers> {
            TransfersScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Search> {
            SearchScreen(
                onBack = { navController.popBackStackOnce() },
                onOpenFile = { id, sequence ->
                    navController.navigateOnce(sequence.routeFor(id))
                },
                onOpenFolder = { folderId, fileId ->
                    navController.navigateOnce(Route.Files(folderId, fileId))
                },
                onAskAssistant = { navController.navigateOnce(Route.Assistant(it.takeIf(String::isNotBlank))) }
            )
        }
        composable<Route.Assistant> {
            AssistantScreen(
                onBack = { navController.popBackStackOnce() },
                onOpenFile = { id, sequence -> navController.navigateOnce(sequence.routeFor(id)) },
                onOpenSettings = {
                    navController.navigateOnce(Route.SettingsSection(SettingsSectionType.ASSISTANT.name))
                },
                onOpenTasks = { navController.navigateOnce(Route.AssistantTasks) }
            )
        }
        composable<Route.Rules> { RulesScreen(onBack = { navController.popBackStackOnce() }) }
        composable<Route.Reminders> {
            RemindersScreen(
                onBack = { navController.popBackStackOnce() },
                onOpenFile = { id, sequence -> navController.navigateOnce(sequence.routeFor(id)) }
            )
        }
        composable<Route.BackupCheck> {
            BackupCheckScreen(
                onBack = { navController.popBackStackOnce() },
                onOpenFile = { id, sequence -> navController.navigateOnce(sequence.routeFor(id)) }
            )
        }
        composable<Route.PhotoMap> {
            PhotoMapScreen(
                onBack = { navController.popBackStackOnce() },
                onOpenFile = { id, sequence -> navController.navigateOnce(sequence.routeFor(id)) }
            )
        }
        composable<Route.PhotoCleanup> {
            PhotoCleanupScreen(
                onBack = { navController.popBackStackOnce() },
                onOpenFile = { id, sequence -> navController.navigateOnce(sequence.routeFor(id)) }
            )
        }
        composable<Route.SignPdf> { SignPdfScreen(onBack = { navController.popBackStackOnce() }) }
        composable<Route.FolderSync> { FolderSyncScreen(onBack = { navController.popBackStackOnce() }) }
        composable<Route.Slideshow> { SlideshowScreen(onBack = { navController.popBackStackOnce() }) }
        composable<Route.People> { PeopleScreen(onBack = { navController.popBackStackOnce() }, onOpen = { navController.navigateOnce(Route.Person(it)) }) }
        composable<Route.Person> { PersonScreen(onBack = { navController.popBackStackOnce() }, onOpenFile = { id, sequence -> navController.navigateOnce(sequence.routeFor(id)) }) }
        composable<Route.MarkPdf> { MarkPdfScreen(onBack = { navController.popBackStackOnce() }) }
        composable<Route.AssistantTasks> { TasksScreen(onBack = { navController.popBackStackOnce() }, onOpenChat = { navController.navigateOnce(Route.Assistant(chatId = it)) }) }
        composable<Route.Activity> { ActivityScreen(onBack = { navController.popBackStackOnce() }) }
        composable<Route.MonthlyReport> { MonthlyReportScreen(onBack = { navController.popBackStackOnce() }) }
        composable<Route.PhotoEditor> { PhotoEditorScreen(onBack = { navController.popBackStackOnce() }) }
        composable<Route.Playlists> {
            PlaylistsScreen(
                onBack = { navController.popBackStackOnce() },
                onOpen = { navController.navigateOnce(Route.Playlist(it)) }
            )
        }
        composable<Route.Playlist> {
            PlaylistScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Collection> {
            CollectionScreen(
                onBack = { navController.popBackStackOnce() },
                onOpenFile = { id, sequence ->
                    navController.navigateOnce(sequence.routeFor(id))
                },
                onOpenFolder = { navController.navigateOnce(Route.Files(it)) }
            )
        }
        composable<Route.NoteEditor> {
            NoteEditorScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Channels> {
            ChannelsScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Trash> {
            TrashScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Settings> {
            UnderBottomBar {
                SettingsScreen(
                    onBack = null,
                    onOpenSection = { section ->
                        navController.navigateOnce(Route.SettingsSection(section.name))
                    }
                )
            }
        }
        composable<Route.SettingsSection> { entry ->
            val route = entry.toRoute<Route.SettingsSection>()
            val section = SettingsSectionType.entries
                .firstOrNull { it.name == route.section }
                ?: SettingsSectionType.ACCOUNT
            SettingsSectionScreen(
                section = section,
                onOpenChannels = { navController.navigateOnce(Route.Channels) },
                onBack = { navController.popBackStackOnce() },
                onOpenExclusions = { navController.navigateOnce(Route.Exclusions) },
                onOpenProxy = { navController.navigateOnce(Route.Proxy) },
                onOpenCloudDrive = { navController.navigateOnce(Route.CloudBrowser(it.name)) },
                onOpenTasks = { navController.navigateOnce(Route.AssistantTasks) },
                onLoggedOut = {
                    navController.navigateOnce(Route.Onboarding) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }
        composable<Route.StorageAnalysis> {
            StorageAnalysisScreen(
                onBack = { navController.popBackStackOnce() },
                onOpenFile = { id, sequence -> navController.navigateOnce(sequence.routeFor(id)) },
                onOpenFolder = { navController.navigateOnce(Route.Files(it)) }
            )
        }
        composable<Route.CloudBrowser> {
            CloudBrowserScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Exclusions> {
            ExclusionsScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Proxy> {
            ProxyScreen(onBack = { navController.popBackStackOnce() })
        }
    }
}

private fun tabEnterFor(vertical: Boolean, forward: Boolean, rtl: Boolean) =
    if (vertical) NavigationTransitions.tabEnterVertical(forward)
    else NavigationTransitions.tabEnter(forward, rtl)

private fun tabExitFor(vertical: Boolean, forward: Boolean, rtl: Boolean) =
    if (vertical) NavigationTransitions.tabExitVertical(forward)
    else NavigationTransitions.tabExit(forward, rtl)
