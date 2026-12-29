package com.drdisagree.teledrive.presentation.search

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.SavedStateHandle
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.model.FileTag
import com.drdisagree.teledrive.domain.model.TagColor
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TagRepository
import com.drdisagree.teledrive.domain.usecase.MakeAvailableOfflineUseCase
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.platform.FileSharer
import com.drdisagree.teledrive.presentation.platform.LocalFileSharer
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.platform.PlatformCapabilities
import com.drdisagree.teledrive.presentation.preview.PreviewLists
import com.drdisagree.teledrive.testing.unused
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchPagingTest {
    companion object {
        @JvmStatic
        @BeforeClass
        fun setupDispatcher() = Dispatchers.setMain(Dispatchers.Unconfined)

        @JvmStatic
        @AfterClass
        fun resetDispatcher() = Dispatchers.resetMain()
    }

    @get:Rule
    val rule = createComposeRule()

    private val matches = (1..600).map { file("report-$it.txt", "f$it") }

    private val files = object : FileRepository by unused() {
        override fun observeFolderPath(folderId: String) = flowOf(emptyList<DriveFolder>())
        override fun searchFolders(
            query: String,
            showHidden: Boolean,
            showArchived: Boolean,
            underFolderId: String?
        ) = flowOf(emptyList<DriveFolder>())
        override fun pagedFiles(spec: FileQuerySpec) = flowOf(PagingData.from(matches)).also { asked = spec }
        override suspend fun fileIds(spec: FileQuerySpec) = matches.map { it.id }
        override fun observeFilesByIds(ids: List<String>) =
            flowOf(matches.filter { it.id in ids })
    }

    private var asked: FileQuerySpec? = null

    private val settings = object : SettingsRepository by unused() {
        override val preferences = flowOf(UserPreferences())
    }

    private val tags = object : TagRepository by unused() {
        override fun observeTags() = flowOf(listOf(FileTag("Work", TagColor.BLUE, fileCount = 3)))
    }

    @Test
    fun `words that mean a filter become one and a tag chip narrows it`() {
        val lists = PreviewLists()
        val model = SearchViewModel(
            SavedStateHandle(mapOf("text" to "photos larger than 10 MB beach")),
            files,
            unused(),
            unused(),
            MakeAvailableOfflineUseCase(files, unused()),
            UserNotices(),
            settings,
            tags,
            lists,
            unused()
        )
        rule.setContent {
            CompositionLocalProvider(LocalPlatformCapabilities provides FakeCapabilities) {
                model.pagedResults.collectAsLazyPagingItems()
                model.uiState.collectAsState()
            }
        }
        rule.waitUntil(5000) { model.uiState.value.understood.isNotEmpty() && asked != null }
        assertEquals(null, asked?.nameQuery)
        assertEquals(listOf(FileCategory.IMAGE), asked?.content?.categories)
        assertEquals(10L * 1024 * 1024, asked?.content?.minSizeBytes)
        assertEquals(listOf("beach"), asked?.content?.terms)

        model.setTag("Work")
        rule.waitUntil(5000) { asked?.content?.tags == listOf("Work") }
        assertEquals(asked, lists.specOf(requireNotNull(model.previewSequence().listKey)))
    }

    @Test
    fun `results load lazily and select all covers every match`() {
        val model = SearchViewModel(
            SavedStateHandle(),
            files,
            unused(),
            unused(),
            MakeAvailableOfflineUseCase(files, unused()),
            UserNotices(),
            settings,
            tags,
            PreviewLists(),
            unused()
        )
        rule.setContent {
            CompositionLocalProvider(
                LocalPlatformCapabilities provides FakeCapabilities,
                LocalFileSharer provides FileSharer { _, _, _ -> }
            ) {
                SearchScreen({}, { _, _ -> }, { _, _ -> }, viewModel = model)
            }
        }
        model.setQuery("report")
        rule.waitUntil(5000) { rule.onAllNodes(hasText("report-1.txt")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("report-600.txt"))
        rule.onNodeWithText("report-600.txt").assertExists()

        model.selectAll()
        rule.waitUntil(5000) { model.uiState.value.selectedFiles.size == 600 }
        assertEquals(600, model.uiState.value.selection.size)

        model.setQuery("other")
        rule.waitUntil(5000) { model.uiState.value.selection.isEmpty() }
        assertTrue(model.uiState.value.selectedFiles.isEmpty())
    }

    private fun file(name: String, id: String) = DriveFile(
        id, null, name, 12, "text/plain", FileCategory.DOCUMENT, null, null,
        1, null, null, null, BackupState.NONE, isHidden = false, isArchived = false,
        isFavorite = false, isEncrypted = false, width = null, height = null, durationMs = null,
        trashedAt = null, createdAt = 1, modifiedAt = 1, addedAt = 1
    )

    private object FakeCapabilities : PlatformCapabilities {
        override val supportsAutoBackup = false
        override val supportsBackupConditions = false
        override val supportsNotificationSettings = false
        override val detectsMeteredNetworks = false
        override val supportsBackgroundPlayback = false
        override val supportsStartWithComputer = false
        override val requiresPermissions = false
        override val supportsPullToRefresh = false
        override val supportsAppLock = false
        override val usesRemoteControl = false
        override val supportsScreenCaptureBlocking = false
        override val supportsDynamicColor = false
        override val usesPointerSelection = false
    }
}
