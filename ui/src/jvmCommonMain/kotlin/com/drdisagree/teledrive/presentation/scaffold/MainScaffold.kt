package com.drdisagree.teledrive.presentation.scaffold

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.window.core.layout.WindowSizeClass
import com.drdisagree.teledrive.core.ai.AssistantSession
import com.drdisagree.teledrive.core.ai.AssistantTasks
import com.drdisagree.teledrive.core.common.NotificationDestinations
import com.drdisagree.teledrive.core.files.LinkDownloads
import com.drdisagree.teledrive.core.files.PendingShare
import com.drdisagree.teledrive.core.media.queue.AudioQueue
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.data.repository.AppDataBackup
import com.drdisagree.teledrive.domain.model.StartPage
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.DpRect
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.components.enterFromSideOnly
import com.drdisagree.teledrive.presentation.components.glass.LocalLiquidGlass
import com.drdisagree.teledrive.presentation.components.glass.glassSource
import com.drdisagree.teledrive.presentation.components.glass.rememberGlassBackdrop
import com.drdisagree.teledrive.presentation.files.fab.FilesFabHost
import com.drdisagree.teledrive.presentation.files.fab.FilesFabState
import com.drdisagree.teledrive.presentation.files.fab.LocalFilesFab
import com.drdisagree.teledrive.presentation.navigateTopLevel
import com.drdisagree.teledrive.presentation.navigation.AppNavHost
import com.drdisagree.teledrive.presentation.navigation.BottomBarHeight
import com.drdisagree.teledrive.presentation.navigation.LocalBottomBarHeight
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.navigation.TabSwitch
import com.drdisagree.teledrive.presentation.navigation.TopLevelDestination
import com.drdisagree.teledrive.presentation.platform.LocalDocumentScanner
import com.drdisagree.teledrive.presentation.platform.LocalMultiFilePicker
import com.drdisagree.teledrive.presentation.playlist.LocalMiniPlayerHeight
import com.drdisagree.teledrive.presentation.playlist.MiniPlayer
import com.drdisagree.teledrive.presentation.playlist.MiniPlayerHeight
import com.drdisagree.teledrive.presentation.playlist.NowPlayingSheet
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.presentation.tools.FileToolRequest
import com.drdisagree.teledrive.presentation.tools.LocalFileTools
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_answered
import com.drdisagree.teledrive.resources.ai_view
import com.drdisagree.teledrive.resources.autotasks_done
import com.drdisagree.teledrive.resources.autotasks_done_held
import com.drdisagree.teledrive.resources.link_bad
import com.drdisagree.teledrive.resources.link_done
import com.drdisagree.teledrive.resources.link_interrupted
import com.drdisagree.teledrive.resources.link_no_space
import com.drdisagree.teledrive.resources.link_page
import com.drdisagree.teledrive.resources.link_refused
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
internal fun MainScaffold(
    pendingShare: PendingShare,
    onboardingComplete: Boolean,
    startPage: StartPage,
    notificationDestination: String?,
    onDestinationHandled: () -> Unit,
    onUpdateRequested: () -> Unit,
    driveMissing: Flow<Unit>
) {
    val navController = rememberNavController()
    val tabSwitch = remember { TabSwitch() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val useRail = windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND
    )
    val isTopLevel = TopLevelDestination.entries.any { destination ->
        currentDestination.belongsTo(destination, useRail)
    }

    val startDestination: Route = if (onboardingComplete) Route.Home else Route.Onboarding

    var startPageOpened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(onboardingComplete) {
        if (startPageOpened) return@LaunchedEffect
        startPageOpened = true
        val page = when (startPage) {
            StartPage.HOME -> return@LaunchedEffect
            StartPage.FILES -> TopLevelDestination.FILES
            StartPage.GALLERY -> TopLevelDestination.GALLERY
        }
        if (!onboardingComplete || notificationDestination != null) return@LaunchedEffect
        navController.currentBackStackEntryFlow.first()
        navController.navigate(page.route) { launchSingleTop = true }
    }

    LaunchedEffect(Unit) {
        driveMissing.collect {
            val graphReady = withTimeoutOrNull(NAV_READY_TIMEOUT_MS.milliseconds) {
                while (navController.currentBackStackEntry == null) delay(NAV_READY_POLL_MS.milliseconds)
                true
            } == true
            if (graphReady) navController.navigate(Route.Channels)
        }
    }

    val assistant = koinInject<AssistantSession>()
    val files = koinInject<FileRepository>()
    LaunchedEffect(assistant) {
        assistant.destinations.collect { destination ->
            val route = destination.route(files)
            if (navController.currentBackStackEntry != null) navController.navigate(route) { launchSingleTop = true }
        }
    }
    val tools = LocalFileTools.current
    LaunchedEffect(tools) { tools.routes.collect { navController.navigate(it) { launchSingleTop = true } } }
    val notices = koinInject<UserNotices>()
    LaunchedEffect(assistant) {
        assistant.finished.collect { chatId ->
            if (navController.currentDestination?.hasRoute(Route.Assistant::class) == true) return@collect
            notices.offer(UiText.Resource(Res.string.ai_answered), UiText.Resource(Res.string.ai_view)) {
                navController.navigate(Route.Assistant(chatId = chatId)) { launchSingleTop = true }
            }
        }
    }
    val scheduled = koinInject<AssistantTasks>()
    LaunchedEffect(scheduled) {
        scheduled.results.collect { result ->
            val message = if (result.outcome.held > 0) Res.string.autotasks_done_held else Res.string.autotasks_done
            notices.offer(UiText.Resource(message, result.task.title), UiText.Resource(Res.string.ai_view)) {
                navController.navigate(Route.Assistant(chatId = result.outcome.chatId)) { launchSingleTop = true }
            }
        }
    }
    val links = koinInject<LinkDownloads>()
    LaunchedEffect(links) {
        links.results.collect { result ->
            when (result) {
                is LinkDownloads.Result.Done -> notices.offer(
                    UiText.Resource(Res.string.link_done, result.name), UiText.Resource(Res.string.ai_view)
                ) {
                    navController.navigate(PreviewSequence().routeFor(result.fileId)) { launchSingleTop = true }
                }

                is LinkDownloads.Result.Failed -> notices.post(UiText.Resource(result.problem.textRes))
            }
        }
    }
    val folderLock = koinInject<FolderLock>()
    LaunchedEffect(folderLock) {
        folderLock.interrupted.collect { navController.popBackStack<Route.Files>(inclusive = false) }
    }
    LaunchedEffect(currentDestination?.route) {
        // These list or show something else, so the user has left the locked folders.
        if (currentDestination != null && LEAVES_LOCKED.any { currentDestination.hasRoute(it) }) folderLock.close()
    }
    val appData = koinInject<AppDataBackup>()
    LaunchedEffect(onboardingComplete) {
        if (onboardingComplete && appData.shouldOffer()) tools.open(FileToolRequest.RestoreAppData)
    }
    val queue = koinInject<AudioQueue>()
    val audio by queue.state.collectAsStateWithLifecycle()
    var nowPlayingOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(onboardingComplete) {
        if (onboardingComplete) return@LaunchedEffect
        val graphReady = withTimeoutOrNull(NAV_READY_TIMEOUT_MS.milliseconds) {
            while (navController.currentBackStackEntry == null) delay(NAV_READY_POLL_MS.milliseconds)
            true
        } == true
        if (!graphReady) return@LaunchedEffect
        if (navController.currentDestination?.hasRoute(Route.Onboarding::class) == true) {
            return@LaunchedEffect
        }
        navController.navigate(Route.Onboarding) { popUpTo(0) { inclusive = true } }
    }

    val uploadPicker = LocalMultiFilePicker.current
    val scanner = LocalDocumentScanner.current
    LaunchedEffect(notificationDestination, onboardingComplete) {
        val target = notificationDestination ?: return@LaunchedEffect
        if (!onboardingComplete) return@LaunchedEffect

        val graphReady = withTimeoutOrNull(NAV_READY_TIMEOUT_MS.milliseconds) {
            while (navController.currentBackStackEntry == null) delay(NAV_READY_POLL_MS.milliseconds)
            true
        } == true
        if (!graphReady) return@LaunchedEffect

        when (target) {
            NotificationDestinations.TRANSFERS -> navController.navigate(Route.Transfers)
            NotificationDestinations.FILES -> navController.navigate(Route.Files())
            NotificationDestinations.NOTE -> navController.navigate(
                Route.NoteEditor(sharedText = pendingShare.text.value)
            )

            NotificationDestinations.UPDATE -> onUpdateRequested()
            NotificationDestinations.PLAYLISTS -> navController.navigate(Route.Playlists)
            NotificationDestinations.ASSISTANT -> navController.navigate(Route.Assistant())
            NotificationDestinations.TALK -> navController.navigate(Route.Assistant(talk = true))
            NotificationDestinations.REMINDERS -> navController.navigate(Route.Reminders)
            NotificationDestinations.SEARCH -> navController.navigate(Route.Search())
            // The files screen asks where whatever was picked should go.
            NotificationDestinations.UPLOAD -> {
                navController.navigate(Route.Files())
                uploadPicker.pick(pendingShare::offer)
            }

            NotificationDestinations.SCAN -> {
                navController.navigate(Route.Files())
                scanner?.scan { tools.open(FileToolRequest.TidyScan(it, null)) }
            }

            else -> Unit
        }
        onDestinationHandled()
    }

    val showRail = useRail && isTopLevel
    val railSide = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AnimatedVisibility(
            visible = showRail,
            enter = expandHorizontally(railSizeSpec(), expandFrom = Alignment.Start) +
                    slideInHorizontally(barSlideSpec()) { width -> railSide * width },
            exit = shrinkHorizontally(railSizeSpec(), shrinkTowards = Alignment.Start) +
                    slideOutHorizontally(barSlideSpec()) { width -> railSide * width }
        ) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.enterFromSideOnly()
            ) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected =
                        currentDestination.belongsTo(destination, useRail)
                    NavigationRailItem(
                        selected = selected,
                        onClick = {
                            if (currentDestination?.hasRoute(destination.route::class) != true) {
                                val from = TopLevelDestination.entries.indexOfFirst {
                                    currentDestination.belongsTo(it, useRail)
                                }
                                navigateTopLevel(navController, tabSwitch, from, destination)
                            }
                        },
                        icon = {
                            Icon(
                                if (selected) destination.selectedIcon else destination.icon,
                                contentDescription = stringResource(destination.labelRes)
                            )
                        },
                        label = { Text(stringResource(destination.labelRes)) }
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            val navBackdrop = if (LocalLiquidGlass.current) rememberGlassBackdrop() else null
            val filesFab = remember { FilesFabState() }
            val onPlaylists = currentDestination?.hasRoute(Route.Playlists::class) == true ||
                currentDestination?.hasRoute(Route.Playlist::class) == true
            val miniPlayerShown = audio.current != null && (isTopLevel || onPlaylists)
            val miniPlayerHeight = if (audio.current != null) MiniPlayerHeight else 0.dp
            val barHeight = if (!useRail && isTopLevel) BottomBarHeight else 0.dp
            CompositionLocalProvider(
                LocalBottomBarHeight provides (if (showRail) 0.dp else BottomBarHeight) + miniPlayerHeight,
                LocalMiniPlayerHeight provides miniPlayerHeight,
                LocalFilesFab provides filesFab
            ) {
                AppNavHost(
                    navController = navController,
                    startDestination = startDestination,
                    tabSwitch = tabSwitch,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (showRail) {
                                Modifier.consumeWindowInsets(
                                    WindowInsets.systemBars.union(WindowInsets.displayCutout)
                                        .only(WindowInsetsSides.Start)
                                )
                            } else {
                                Modifier
                            }
                        )
                        .glassSource(navBackdrop),
                    verticalTabMotion = useRail
                )
            }
            if (!useRail) {
                var navSlots by remember { mutableStateOf(emptyMap<Int, DpRect>()) }
                val topLevelIndex = TopLevelDestination.entries.indexOfFirst { destination ->
                    currentDestination.belongsTo(destination, useRail)
                }
                var selectedNavIndex by remember { mutableIntStateOf(0) }
                LaunchedEffect(topLevelIndex) {
                    if (topLevelIndex >= 0) selectedNavIndex = topLevelIndex
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = isTopLevel,
                    enter = slideInVertically(barSlideSpec()) { height -> height } +
                            fadeIn(tween(BAR_SLIDE_MS)),
                    exit = slideOutVertically(barSlideSpec()) { height -> height } +
                            fadeOut(tween(BAR_SLIDE_MS)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    FloatingNavigationBar(
                        backdrop = navBackdrop,
                        selectedIndex = selectedNavIndex,
                        onNavigate = {
                            navigateTopLevel(navController, tabSwitch, selectedNavIndex, it)
                        },
                        slots = navSlots,
                        onSlotMeasured = { index, slot ->
                            if (navSlots[index] != slot) navSlots = navSlots + (index to slot)
                        }
                    )
                }
            }
            val miniPlayerLift by animateDpAsState(if (barHeight > 0.dp) barHeight - 4.dp else 8.dp, label = "miniPlayer")
            androidx.compose.animation.AnimatedVisibility(
                visible = miniPlayerShown,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = miniPlayerLift)
            ) {
                MiniPlayer(state = audio, queue = queue, onOpen = { nowPlayingOpen = true })
            }
            if (nowPlayingOpen) {
                NowPlayingSheet(state = audio, queue = queue, onDismiss = { nowPlayingOpen = false })
            }
            NoticeHost(
                bottomInset = barHeight + if (miniPlayerShown) miniPlayerHeight else 0.dp,
                backdrop = navBackdrop,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
            FilesFabHost(
                state = filesFab,
                onFilesScreen = currentDestination?.hasRoute(Route.Files::class) == true,
                navigationKey = backStackEntry?.id
            )
        }
    }
}

/** One spec for both directions so the bar leaves exactly the way it arrives. */
private fun railSizeSpec() = tween<IntSize>(
    durationMillis = BAR_SLIDE_MS,
    easing = FastOutSlowInEasing
)

private fun barSlideSpec() = tween<IntOffset>(
    durationMillis = BAR_SLIDE_MS,
    easing = FastOutSlowInEasing
)

private fun NavDestination?.belongsTo(destination: TopLevelDestination, rail: Boolean): Boolean {
    if (this == null) return false
    if (hasRoute(destination.route::class)) return true
    return when (destination) {
        TopLevelDestination.GALLERY -> hasRoute(Route.GalleryAlbum::class)
        TopLevelDestination.SETTINGS -> rail && (
                hasRoute(Route.SettingsSection::class) ||
                        hasRoute(Route.Channels::class) ||
                        hasRoute(Route.Exclusions::class) ||
                        hasRoute(Route.Proxy::class)
                )

        else -> false
    }
}

private const val BAR_SLIDE_MS = 450

private const val NAV_READY_TIMEOUT_MS = 5_000L
private const val NAV_READY_POLL_MS = 50L

private val LinkDownloads.Problem.textRes: StringResource
    get() = when (this) {
        LinkDownloads.Problem.BAD_LINK -> Res.string.link_bad
        LinkDownloads.Problem.WEB_PAGE -> Res.string.link_page
        LinkDownloads.Problem.REFUSED -> Res.string.link_refused
        LinkDownloads.Problem.NO_SPACE -> Res.string.link_no_space
        LinkDownloads.Problem.INTERRUPTED -> Res.string.link_interrupted
    }

private val LEAVES_LOCKED = listOf(
    Route.Home::class, Route.Gallery::class, Route.Transfers::class, Route.Settings::class, Route.Search::class,
    Route.Trash::class, Route.Channels::class, Route.Reminders::class, Route.Activity::class, Route.People::class, Route.FolderSync::class, Route.Playlists::class
)
